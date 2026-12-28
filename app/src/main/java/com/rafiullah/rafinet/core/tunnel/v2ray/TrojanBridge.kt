package com.rafiullah.rafinet.core.tunnel.v2ray

import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.tunnel.SshTunnelHelpers
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Real pure-Kotlin Trojan-over-TLS local SOCKS5 bridge.
 * Protocol specification:
 *   TLS -> HEX(SHA-224(password)) + "\r\n" + CMD(0x01) + ATYP + DST.ADDR + DST.PORT + "\r\n" + payload
 */
class TrojanBridge(
    private val localPort: Int = 10808,
    private val protectSocket: (Socket) -> Boolean
) : Closeable {

    private val isRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val executor = ThreadPoolExecutor(
        2, 96, 60L, TimeUnit.SECONDS,
        SynchronousQueue(),
        ThreadPoolExecutor.DiscardPolicy()
    )

    fun isActive(): Boolean = isRunning.get() && serverSocket?.isClosed == false

    fun start(profile: ServerProfile): Boolean {
        if (isRunning.getAndSet(true)) return true
        val password = (profile.v2rayUuid ?: profile.password).orEmpty()
        if (password.isBlank()) {
            AppLogger.e(TAG, "Trojan password is empty")
            isRunning.set(false)
            return false
        }
        val passwordHash = sha224Hex(password).toByteArray(Charsets.US_ASCII)

        val latch = CountDownLatch(1)
        val bound = AtomicBoolean(false)

        executor.execute {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), localPort), 128)
                serverSocket = ss
                bound.set(true)
                AppLogger.i(TAG, "Trojan-TLS SOCKS5 bridge listening on 127.0.0.1:$localPort")
                latch.countDown()

                while (isRunning.get() && !ss.isClosed) {
                    try {
                        val client = ss.accept()
                        client.tcpNoDelay = true
                        executor.execute { handleClient(client, profile, passwordHash) }
                    } catch (e: Exception) {
                        if (isRunning.get()) {
                            AppLogger.w(TAG, "Trojan accept error: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed binding Trojan bridge on port $localPort: ${e.message}", e)
                isRunning.set(false)
                latch.countDown()
            }
        }

        return try {
            latch.await(3, TimeUnit.SECONDS) && bound.get()
        } catch (_: InterruptedException) {
            false
        }
    }

    private fun handleClient(client: Socket, profile: ServerProfile, passwordHash: ByteArray) {
        var remote: Socket? = null
        try {
            val cIn = client.getInputStream()
            val cOut = client.getOutputStream()

            // SOCKS5 Greeting
            if (cIn.read() != 0x05) return
            val nMethods = cIn.read()
            if (nMethods > 0) cIn.readFully(ByteArray(nMethods))
            cOut.write(byteArrayOf(0x05, 0x00))
            cOut.flush()

            // SOCKS5 CONNECT Request
            val ver = cIn.read()
            val cmd = cIn.read()
            cIn.read() // RSV
            val atyp = cIn.read()
            if (ver != 0x05 || cmd != 0x01) {
                cOut.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                cOut.flush()
                return
            }

            val addrBytes: ByteArray = when (atyp) {
                0x01 -> ByteArray(4).also { cIn.readFully(it) }
                0x03 -> {
                    val len = cIn.read().coerceAtLeast(0)
                    val domain = ByteArray(len).also { cIn.readFully(it) }
                    byteArrayOf(len.toByte()) + domain
                }
                0x04 -> ByteArray(16).also { cIn.readFully(it) }
                else -> return
            }
            val portBytes = ByteArray(2).also { cIn.readFully(it) }

            remote = connectTlsSocket(profile)
            val rIn = remote.getInputStream()
            val rOut = remote.getOutputStream()

            // Build Trojan header: SHA224(pass) + CRLF + CMD(0x01) + ATYP + ADDR + PORT + CRLF
            val header = ArrayList<Byte>(passwordHash.size + addrBytes.size + 8)
            passwordHash.forEach { header.add(it) }
            header.add('\r'.code.toByte())
            header.add('\n'.code.toByte())
            header.add(0x01) // TCP CONNECT
            header.add(atyp.toByte())
            addrBytes.forEach { header.add(it) }
            portBytes.forEach { header.add(it) }
            header.add('\r'.code.toByte())
            header.add('\n'.code.toByte())

            rOut.write(header.toByteArray())
            rOut.flush()

            // SOCKS5 Success
            cOut.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0, 0))
            cOut.flush()

            val f1 = executor.submit {
                pipe(cIn, rOut)
                runCatching { remote.close() }
            }
            val f2 = executor.submit {
                pipe(rIn, cOut)
                runCatching { client.close() }
            }
            runCatching { f1.get(120, TimeUnit.SECONDS) }
            runCatching { f2.get(120, TimeUnit.SECONDS) }
        } catch (_: Exception) {
        } finally {
            runCatching { remote?.close() }
            runCatching { client.close() }
        }
    }

    private fun connectTlsSocket(profile: ServerProfile): SSLSocket {
        val raw = Socket()
        raw.tcpNoDelay = true
        raw.keepAlive = true
        protectSocket(raw)
        raw.connect(InetSocketAddress(profile.host, profile.port), 12_000)

        val sslContext = SSLContext.getInstance("TLS")
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        })
        sslContext.init(null, trustAll, SecureRandom())

        val sni = profile.sni.trim().ifBlank { profile.host }
        val peerHost = if (!SshTunnelHelpers.isIpLiteral(sni)) sni else profile.host
        val tls = sslContext.socketFactory.createSocket(raw, peerHost, profile.port, true) as SSLSocket
        tls.useClientMode = true
        tls.tcpNoDelay = true
        tls.soTimeout = 20_000

        if (!SshTunnelHelpers.isIpLiteral(sni)) {
            val params = tls.sslParameters
            runCatching { params.serverNames = listOf(SNIHostName(sni)) }
            tls.sslParameters = params
        }
        tls.startHandshake()
        return tls
    }

    private fun pipe(input: InputStream, output: OutputStream) {
        val buf = ByteArray(16384)
        try {
            while (isRunning.get()) {
                val n = input.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
                output.flush()
            }
        } catch (_: Exception) {
        }
    }

    private fun InputStream.readFully(bytes: ByteArray) {
        var offset = 0
        while (offset < bytes.size) {
            val count = read(bytes, offset, bytes.size - offset)
            if (count < 0) throw java.io.EOFException("Premature EOF")
            offset += count
        }
    }

    override fun close() {
        isRunning.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { executor.shutdownNow() }
        AppLogger.i(TAG, "Trojan-TLS bridge stopped")
    }

    companion object {
        private const val TAG = "TrojanBridge"

        fun sha224Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-224").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
