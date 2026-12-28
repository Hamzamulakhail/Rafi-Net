package com.rafiullah.rafinet.core.tunnel.proxy

import android.util.Base64
import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.ServerProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

class HttpConnectBridge(
    private val scope: CoroutineScope,
    private val protectSocket: (Socket) -> Boolean,
    private val localPort: Int = 10809
) {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val TAG = "HttpConnectBridge"

    fun start(profile: ServerProfile) {
        stop()
        serverJob = scope.launch(Dispatchers.IO) {
            try {
                val server = ServerSocket(localPort, 50, InetAddress.getByName("127.0.0.1"))
                serverSocket = server
                AppLogger.i(TAG, "Local SOCKS5-to-HTTP-CONNECT adapter listening on 127.0.0.1:$localPort")

                while (isActive) {
                    val clientSocket = server.accept()
                    launch(Dispatchers.IO) {
                        handleSocksClient(clientSocket, profile)
                    }
                }
            } catch (e: Exception) {
                if (isActive) {
                    AppLogger.w(TAG, "HttpConnectBridge server stopped: ${e.message}")
                }
            }
        }
    }

    private suspend fun handleSocksClient(clientSocket: Socket, profile: ServerProfile) {
        try {
            clientSocket.tcpNoDelay = true
            val clientIn = clientSocket.getInputStream()
            val clientOut = clientSocket.getOutputStream()

            // 1. SOCKS5 Method Negotiation
            val version = clientIn.read()
            if (version != 5) {
                clientSocket.close()
                return
            }
            val numMethods = clientIn.read()
            val methods = ByteArray(numMethods)
            clientIn.read(methods)

            // Reply: No authentication required (0x00)
            clientOut.write(byteArrayOf(0x05, 0x00))
            clientOut.flush()

            // 2. SOCKS5 Connection Request
            val reqVer = clientIn.read()
            val cmd = clientIn.read()
            clientIn.read() // RSV
            val atyp = clientIn.read()

            if (reqVer != 5 || cmd != 1) { // Only TCP CONNECT supported
                clientOut.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0)) // Command not supported
                clientOut.flush()
                clientSocket.close()
                return
            }

            val targetHost = when (atyp) {
                1 -> { // IPv4
                    val ip = ByteArray(4)
                    clientIn.read(ip)
                    InetAddress.getByAddress(ip).hostAddress
                }
                3 -> { // Domain name
                    val len = clientIn.read()
                    val domainBytes = ByteArray(len)
                    clientIn.read(domainBytes)
                    String(domainBytes, Charsets.UTF_8)
                }
                4 -> { // IPv6
                    val ip = ByteArray(16)
                    clientIn.read(ip)
                    InetAddress.getByAddress(ip).hostAddress
                }
                else -> {
                    clientSocket.close()
                    return
                }
            }

            val portHigh = clientIn.read()
            val portLow = clientIn.read()
            val targetPort = (portHigh shl 8) or portLow

            // 3. Connect to upstream HTTP/HTTPS proxy
            val proxySocket = if (profile.tlsEnabled) {
                val raw = Socket()
                protectSocket(raw)
                raw.connect(InetSocketAddress(profile.host, profile.port), 10000)
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val ssl = sslFactory.createSocket(raw, profile.host, profile.port, true) as SSLSocket
                ssl.startHandshake()
                ssl
            } else {
                val raw = Socket()
                protectSocket(raw)
                raw.connect(InetSocketAddress(profile.host, profile.port), 10000)
                raw
            }
            proxySocket.tcpNoDelay = true

            val proxyIn = proxySocket.getInputStream()
            val proxyOut = proxySocket.getOutputStream()

            // 4. Send HTTP CONNECT request
            val connectReq = StringBuilder()
            connectReq.append("CONNECT $targetHost:$targetPort HTTP/1.1\r\n")
            connectReq.append("Host: $targetHost:$targetPort\r\n")
            connectReq.append("User-Agent: Mozilla/5.0 RafiNet/1.0\r\n")
            connectReq.append("Proxy-Connection: Keep-Alive\r\n")

            if (!profile.proxyUsername.isNullOrBlank()) {
                val authString = "${profile.proxyUsername}:${profile.proxyPassword ?: ""}"
                val encodedAuth = Base64.encodeToString(authString.toByteArray(), Base64.NO_WRAP)
                connectReq.append("Proxy-Authorization: Basic $encodedAuth\r\n")
            }
            connectReq.append("\r\n")

            proxyOut.write(connectReq.toString().toByteArray(Charsets.US_ASCII))
            proxyOut.flush()

            // 5. Read HTTP response line (e.g. HTTP/1.1 200 Connection Established)
            val responseStatus = readHttpLine(proxyIn)
            if (!responseStatus.contains("200")) {
                AppLogger.w(TAG, "HTTP Proxy CONNECT refused for $targetHost:$targetPort: $responseStatus")
                clientOut.write(byteArrayOf(0x05, 0x05, 0x00, 0x01, 0, 0, 0, 0, 0, 0)) // Connection refused
                clientOut.flush()
                clientSocket.close()
                proxySocket.close()
                return
            }

            // Consume remaining HTTP headers until empty line \r\n
            while (true) {
                val header = readHttpLine(proxyIn)
                if (header.isEmpty()) break
            }

            // 6. Send SOCKS5 Success Response to Client
            clientOut.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            clientOut.flush()

            // 7. Bidirectional data piping
            val pipeJob1 = scope.launch(Dispatchers.IO) { pipe(clientIn, proxyOut) }
            val pipeJob2 = scope.launch(Dispatchers.IO) { pipe(proxyIn, clientOut) }

            pipeJob1.join()
            pipeJob2.join()

        } catch (_: Exception) {
        } finally {
            try { clientSocket.close() } catch (_: Exception) {}
        }
    }

    private fun readHttpLine(inStream: InputStream): String {
        val sb = StringBuilder()
        var b: Int
        while (inStream.read().also { b = it } != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                sb.append(b.toChar())
            }
        }
        return sb.toString()
    }

    private fun pipe(inStream: InputStream, outStream: OutputStream) {
        val buffer = ByteArray(16384)
        try {
            while (true) {
                val read = inStream.read(buffer)
                if (read == -1) break
                outStream.write(buffer, 0, read)
                outStream.flush()
            }
        } catch (_: Exception) {
        } finally {
            try { inStream.close() } catch (_: Exception) {}
            try { outStream.close() } catch (_: Exception) {}
        }
    }

    fun stop() {
        serverJob?.cancel()
        serverJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
    }
}
