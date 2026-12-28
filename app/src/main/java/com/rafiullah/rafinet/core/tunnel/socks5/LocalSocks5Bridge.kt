package com.rafiullah.rafinet.core.tunnel.socks5

import com.rafiullah.rafinet.core.model.AppLogger
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.DirectConnection
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local high-performance SOCKS5 proxy server listening on 127.0.0.1.
 * Multiplexes inbound SOCKS5 CONNECT requests into encrypted SSH direct-tcpip channels.
 * Uses a Semaphore(64) and bounded thread pool to avoid thread creation OOM crashes.
 */
class LocalSocks5Bridge(
    private val port: Int = 10808,
    private val sshClientProvider: () -> SSHClient?
) : Closeable {

    private val isRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val activeConnections = ConcurrentHashMap<Socket, DirectConnection>()
    private val channelSemaphore = Semaphore(64)
    private val executor = java.util.concurrent.ThreadPoolExecutor(
        4, 136, 60L, TimeUnit.SECONDS,
        java.util.concurrent.SynchronousQueue(),
        java.util.concurrent.ThreadPoolExecutor.DiscardPolicy()
    )

    fun start(): Boolean {
        if (isRunning.getAndSet(true)) return serverSocket?.isBound == true && serverSocket?.isClosed == false

        val bindLatch = java.util.concurrent.CountDownLatch(1)
        val boundOk = AtomicBoolean(false)

        executor.execute {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 128)
                serverSocket = ss
                boundOk.set(true)
                AppLogger.i(TAG, "SOCKS5 Bridge listening on 127.0.0.1:$port (Max 64 channels)")
                bindLatch.countDown()

                while (isRunning.get() && !ss.isClosed) {
                    try {
                        val clientSocket = ss.accept()
                        clientSocket.tcpNoDelay = true
                        executor.execute {
                            handleClient(clientSocket)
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
            val input = clientSocket.getInputStream()
            val output = clientSocket.getOutputStream()

            // SOCKS5 Greeting: [VER, NMETHODS, METHODS...]
            val ver = input.read()
            if (ver != 0x05) {
                clientSocket.close()
                return
            }
            val nMethods = input.read()
            val methods = ByteArray(nMethods.coerceAtLeast(0))
            input.readFully(methods)

            // Reply: NO_AUTH_REQUIRED (0x00)
            output.write(byteArrayOf(0x05, 0x00))
            output.flush()

            // Request: [VER=0x05, CMD=0x01(CONNECT), RSV=0x00, ATYP, DST.ADDR, DST.PORT]
            val reqVer = input.read()
            val cmd = input.read()
            val rsv = input.read()
            val atyp = input.read()

            if (reqVer != 0x05 || cmd != 0x01) {
                output.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                clientSocket.close()
                return
            }

            val targetHost: String
            when (atyp) {
                0x01 -> { // IPv4
                    val ip = ByteArray(4)
                    input.readFully(ip)
                    targetHost = InetAddress.getByAddress(ip).hostAddress ?: "127.0.0.1"
                }
                0x03 -> { // Domain name
                    val len = input.read()
                    val domainBytes = ByteArray(len.coerceAtLeast(0))
                    input.readFully(domainBytes)
                    targetHost = String(domainBytes, Charsets.UTF_8)
                }
                0x04 -> { // IPv6
                    val ip6 = ByteArray(16)
                    input.readFully(ip6)
                    targetHost = InetAddress.getByAddress(ip6).hostAddress ?: "::1"
                }
                else -> {
                    output.write(byteArrayOf(0x05, 0x08, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                    output.flush()
                    clientSocket.close()
                    return
                }
            }

            val portHigh = input.read()
            val portLow = input.read()
            val targetPort = (portHigh shl 8) or portLow

            val sshClient = sshClientProvider()
            if (sshClient == null || !sshClient.isConnected || !sshClient.isAuthenticated) {
                output.write(byteArrayOf(0x05, 0x01, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                clientSocket.close()
                return
            }

            // Acquire channel semaphore (limit 64)
            if (!channelSemaphore.tryAcquire(5, TimeUnit.SECONDS)) {
                AppLogger.w(TAG, "SOCKS5 channel pool exhausted (64 active). Dropping connection to $targetHost:$targetPort")
                output.write(byteArrayOf(0x05, 0x04, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                clientSocket.close()
                return
            }
            acquiredSemaphore = true

            // Open SSH direct-tcpip channel to target
            try {
                directChannel = sshClient.newDirectConnection(targetHost, targetPort)
            } catch (e: Exception) {
                AppLogger.d(TAG, "Direct connection to $targetHost:$targetPort rejected by SSH server: ${e.message}")
                output.write(byteArrayOf(0x05, 0x05, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                clientSocket.close()
                return
            }

            activeConnections[clientSocket] = directChannel

            // Reply: SUCCESS (0x00) with bound address 127.0.0.1:0
            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0, 0))
            output.flush()

            val channelIn = directChannel.inputStream
            val channelOut = directChannel.outputStream

            val f1 = executor.submit {
                pipeStream(input, channelOut)
                try { directChannel?.close() } catch (_: Exception) {}
            }
            val f2 = executor.submit {
                pipeStream(channelIn, output)
                try { clientSocket.close() } catch (_: Exception) {}
            }

            try { f1.get(120, TimeUnit.SECONDS) } catch (_: Exception) {}
            try { f2.get(120, TimeUnit.SECONDS) } catch (_: Exception) {}

        } catch (e: Exception) {
            // Client socket closed or EOF
        } finally {
            if (acquiredSemaphore) {
                channelSemaphore.release()
            }
            activeConnections.remove(clientSocket)
            try { directChannel?.close() } catch (_: Exception) {}
            try { clientSocket.close() } catch (_: Exception) {}
        }
    }

    private fun pipeStream(inStream: InputStream, outStream: OutputStream) {
        val buffer = ByteArray(16384)
        try {
            while (isRunning.get()) {
                val read = inStream.read(buffer)
                if (read == -1) break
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
        try {
            serverSocket?.close()
        } catch (_: Exception) {}

        for ((sock, channel) in activeConnections) {
            try { channel.close() } catch (_: Exception) {}
            try { sock.close() } catch (_: Exception) {}
        }
        activeConnections.clear()
        try { executor.shutdownNow() } catch (_: Exception) {}
        AppLogger.i(TAG, "SOCKS5 Bridge stopped")
    }

    companion object {
        private const val TAG = "LocalSocks5Bridge"
    }
}
