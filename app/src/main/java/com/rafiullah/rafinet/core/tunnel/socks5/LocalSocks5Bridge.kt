package com.rafiullah.rafinet.core.tunnel.socks5

import com.rafiullah.rafinet.core.model.AppLogger
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.DirectConnection
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Local SOCKS5 proxy server listening on 127.0.0.1.
 * Multiplexes inbound SOCKS5 CONNECT requests into encrypted SSH direct-tcpip channels.
 */
class LocalSocks5Bridge(
    private val port: Int = 10808,
    private val sshClientProvider: () -> SSHClient?
) : Closeable {

    private val isRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val activeConnections = ConcurrentHashMap<Socket, DirectConnection>()
    private val channelSemaphore = Semaphore(MAX_CHANNELS)
    private val loggedFirstSuccess = AtomicBoolean(false)
    private val rejectedCount = AtomicInteger(0)

    private val executor = ThreadPoolExecutor(
        8,
        256,
        60L,
        TimeUnit.SECONDS,
        SynchronousQueue(),
        ThreadPoolExecutor.AbortPolicy()
    )

    fun start(): Boolean {
        if (isRunning.getAndSet(true)) {
            return serverSocket?.isBound == true && serverSocket?.isClosed == false
        }

        val bindLatch = CountDownLatch(1)
        val boundOk = AtomicBoolean(false)

        executor.execute {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 128)
                serverSocket = ss
                boundOk.set(true)
                AppLogger.i(TAG, "SOCKS5 Bridge listening on 127.0.0.1:$port (Max $MAX_CHANNELS channels)")
                bindLatch.countDown()

                while (isRunning.get() && !ss.isClosed) {
                    try {
                        val clientSocket = ss.accept()
                        clientSocket.tcpNoDelay = true
                        try {
                            executor.execute { handleClient(clientSocket) }
                        } catch (_: Exception) {
                            runCatching { clientSocket.close() }
                            AppLogger.w(TAG, "SOCKS5 worker pool busy; dropped incoming socket cleanly")
                        }
                    } catch (e: Exception) {
                        if (isRunning.get()) {
                            AppLogger.w(TAG, "Error accepting client: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                if (isRunning.get()) {
                    AppLogger.e(TAG, "Failed to bind SOCKS5 server on port $port", e)
                }
                isRunning.set(false)
                bindLatch.countDown()
            }
        }

        return try {
            bindLatch.await(3, TimeUnit.SECONDS) && boundOk.get()
        } catch (_: InterruptedException) {
            false
        }
    }

    private fun handleClient(clientSocket: Socket) {
        var directChannel: DirectConnection? = null
        var acquiredSemaphore = false
        try {
            clientSocket.soTimeout = 15_000
            val input = clientSocket.getInputStream()
            val output = clientSocket.getOutputStream()

            // SOCKS5 Greeting: [VER, NMETHODS, METHODS...]
            val ver = input.read()
            if (ver != 0x05) return
            val nMethods = input.read()
            if (nMethods < 0) return
            val methods = ByteArray(nMethods)
            input.readFully(methods)

            // Reply: NO_AUTH_REQUIRED (0x00)
            output.write(byteArrayOf(0x05, 0x00))
            output.flush()

            // Request: [VER=0x05, CMD=0x01(CONNECT), RSV=0x00, ATYP, DST.ADDR, DST.PORT]
            val reqVer = input.read()
            val cmd = input.read()
            input.read() // RSV
            val atyp = input.read()

            if (reqVer != 0x05 || cmd != 0x01) {
                if (cmd == 0x03) {
                    AppLogger.d(TAG, "SOCKS5 UDP Associate (cmd=0x03) requested; SSH direct-tcpip supports TCP only")
                }
                output.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                return
            }

            val targetHost: String = when (atyp) {
                0x01 -> { // IPv4
                    val ip = ByteArray(4)
                    input.readFully(ip)
                    InetAddress.getByAddress(ip).hostAddress ?: "127.0.0.1"
                }
                0x03 -> { // Domain name
                    val len = input.read()
                    if (len < 0) return
                    val domainBytes = ByteArray(len)
                    input.readFully(domainBytes)
                    String(domainBytes, Charsets.UTF_8)
                }
                0x04 -> { // IPv6
                    val ip6 = ByteArray(16)
                    input.readFully(ip6)
                    InetAddress.getByAddress(ip6).hostAddress ?: "::1"
                }
                else -> {
                    output.write(byteArrayOf(0x05, 0x08, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                    output.flush()
                    return
                }
            }

            val portHigh = input.read()
            val portLow = input.read()
            if (portHigh < 0 || portLow < 0) return
            val targetPort = (portHigh shl 8) or portLow

            val sshClient = sshClientProvider()
            if (sshClient == null || !sshClient.isConnected || !sshClient.isAuthenticated) {
                output.write(byteArrayOf(0x05, 0x01, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                return
            }

            if (!channelSemaphore.tryAcquire(5, TimeUnit.SECONDS)) {
                AppLogger.w(TAG, "SOCKS5 channel pool busy ($MAX_CHANNELS active). Dropping $targetHost:$targetPort")
                output.write(byteArrayOf(0x05, 0x04, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                return
            }
            acquiredSemaphore = true

            try {
                directChannel = sshClient.newDirectConnection(targetHost, targetPort)
            } catch (e: Exception) {
                val count = rejectedCount.incrementAndGet()
                if (count <= 5 || count % 25 == 0) {
                    AppLogger.w(TAG, "SSH direct-tcpip rejected for $targetHost:$targetPort: ${e.message}")
                }
                output.write(byteArrayOf(0x05, 0x05, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                return
            }

            if (loggedFirstSuccess.compareAndSet(false, true)) {
                AppLogger.i(TAG, "First SSH traffic stream opened -> $targetHost:$targetPort")
            }

            activeConnections[clientSocket] = directChannel
            clientSocket.soTimeout = 0

            // Reply: SUCCESS (0x00) with bound address 127.0.0.1:0
            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0, 0))
            output.flush()

            val channel = directChannel
            val channelIn = channel.inputStream
            val channelOut = channel.outputStream

            val pumpUp = runCatching {
                executor.submit {
                    pipeStream(input, channelOut)
                    runCatching { channel.close() }
                    runCatching { clientSocket.close() }
                }
            }.getOrNull()

            if (pumpUp == null) {
                return
            }

            // Downlink runs on current worker thread; closing either side unblocks the peer immediately
            pipeStream(channelIn, output)
            runCatching { clientSocket.close() }
            runCatching { channel.close() }
            runCatching { pumpUp.get(2, TimeUnit.SECONDS) }
        } catch (_: Exception) {
            // Client socket closed or EOF
        } finally {
            if (acquiredSemaphore) {
                channelSemaphore.release()
            }
            activeConnections.remove(clientSocket)
            runCatching { directChannel?.close() }
            runCatching { clientSocket.close() }
        }
    }

    private fun pipeStream(inStream: InputStream, outStream: OutputStream) {
        val buffer = ByteArray(16384)
        try {
            while (isRunning.get()) {
                val read = inStream.read(buffer)
                if (read <= 0) break
                outStream.write(buffer, 0, read)
                outStream.flush()
            }
        } catch (_: Exception) {
        }
    }

    private fun InputStream.readFully(bytes: ByteArray) {
        var offset = 0
        while (offset < bytes.size) {
            val count = read(bytes, offset, bytes.size - offset)
            if (count < 0) throw java.io.EOFException("Premature EOF in SOCKS5 handshake")
            offset += count
        }
    }

    override fun close() {
        isRunning.set(false)
        runCatching { serverSocket?.close() }

        for ((sock, channel) in activeConnections) {
            runCatching { channel.close() }
            runCatching { sock.close() }
        }
        activeConnections.clear()
        runCatching { executor.shutdownNow() }
        AppLogger.i(TAG, "SOCKS5 Bridge stopped")
    }

    companion object {
        private const val TAG = "LocalSocks5Bridge"
        private const val MAX_CHANNELS = 64
    }
}
