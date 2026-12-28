package com.rafiullah.rafinet.core.tunnel

import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.AuthType
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelSettings
import com.rafiullah.rafinet.core.tunnel.socks5.LocalSocks5Bridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import net.schmizz.sshj.DefaultConfig
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.keyprovider.KeyProvider
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class HostKeyMismatchException(
    val serverName: String,
    val host: String,
    val expectedFingerprint: String,
    val actualFingerprint: String,
    val profile: ServerProfile
) : Exception("SSH host key mismatch for $serverName ($host): expected $expectedFingerprint, received $actualFingerprint")

/**
 * Pure JVM-testable helpers for SSH/TLS/Payload negotiation.
 */
object SshTunnelHelpers {
    private val IPV4_REGEX = Regex("^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$")

    /**
     * RFC 6066 strictly forbids IPv4/IPv6 literals inside TLS SNIHostName.
     */
    fun isIpLiteral(value: String): Boolean {
        val trimmed = value.trim().removeSurrounding("[", "]")
        if (trimmed.isEmpty()) return false
        if (IPV4_REGEX.matches(trimmed)) return true
        if (trimmed.contains(':') && trimmed.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) {
            return true
        }
        return false
    }

    /**
     * Expands common HTTP payload placeholders and splits chunks on `[split]`.
     */
    fun expandPayload(
        template: String,
        host: String,
        port: Int,
        sni: String,
        userAgent: String = "Mozilla/5.0 (Linux; Android 14)"
    ): List<String> {
        val effHost = host.trim()
        val effSni = sni.trim().ifBlank { effHost }
        val expanded = template
            .replace("[host_port]", "$effHost:$port")
            .replace("[host]", effHost)
            .replace("[port]", port.toString())
            .replace("[sni]", effSni)
            .replace("[ua]", userAgent)
            .replace("[crlf]", "\r\n")
            .replace("[cr]", "\r")
            .replace("[lf]", "\n")
        return expanded.split("[split]").filter { it.isNotEmpty() }
    }

    /**
     * Checks if the HTTP status line returned by an upgrade/proxy server allows tunneling.
     */
    fun isHttpUpgradeAccepted(statusLine: String): Boolean {
        val trimmed = statusLine.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("SSH-")) return true
        val match = Regex("^HTTP/\\d\\.\\d\\s+(\\d{3})").find(trimmed) ?: return false
        val code = match.groupValues[1].toIntOrNull() ?: return false
        return code in 100..299
    }

    fun friendlyErrorMessage(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            t is HostKeyMismatchException -> msg
            t is SSLHandshakeException -> "TLS handshake failed (${msg.ifBlank { "check port, TLS mode & SNI" }})"
            t is java.net.SocketTimeoutException -> "Connection timed out — check server host, port & internet"
            t is java.net.ConnectException -> "Connection refused — check port (22 for Direct SSH, 443 for Stunnel)"
            t is java.net.UnknownHostException -> "Cannot resolve server hostname"
            msg.contains("Auth fail", ignoreCase = true) ||
                msg.contains("Exhausted available authentication", ignoreCase = true) ||
                t.javaClass.simpleName.contains("UserAuthException") -> "SSH authentication failed — check username and password/key"
            else -> msg.ifBlank { t.javaClass.simpleName }
        }
    }
}

class SshTlsTunnelManager(
    private val scope: CoroutineScope,
    private val protectSocket: (Socket) -> Boolean,
    private val onConnectionLost: () -> Unit,
    private val onHostKeyTofu: ((ServerProfile, String) -> Unit)? = null
) : Closeable {

    private val isConnected = AtomicBoolean(false)
    private var rawSocket: Socket? = null
    private var sslSocket: SSLSocket? = null
    private var relayServer: ServerSocket? = null
    private var relayClient: Socket? = null
    private var sshClient: SSHClient? = null
    private var socksBridge: LocalSocks5Bridge? = null
    private var keepAliveJob: Job? = null

    fun isTunnelActive(): Boolean = isConnected.get() && (sshClient?.isConnected == true)

    suspend fun connect(profile: ServerProfile, settings: TunnelSettings) {
        close()
        val modeLabel = if (profile.tlsEnabled) "SSH+TLS (Stunnel)" else "Direct SSH"
        val effectiveHost = profile.host.trim()
        val effectiveSni = profile.sni.trim()
        AppLogger.i(TAG, "Starting $modeLabel to $effectiveHost:${profile.port} (SNI='$effectiveSni', payload=${!profile.customPayload.isNullOrBlank()})")
        com.rafiullah.rafinet.RafiNetApp.instance?.applicationContext?.let { ctx ->
            com.rafiullah.rafinet.core.model.CrashHandler.logLifecycleEvent(
                ctx,
                "$modeLabel connect to $effectiveHost:${profile.port}"
            )
        }

        // CRITICAL: Open TCP, protect from VPN loop, perform TLS handshake (with SNI/ALPN),
        // and complete any HTTP payload upgrade OURSELVES before handing bytes to sshj.
        // sshj internally calls SocketFactory.createSocket() (0-arg) + Socket.connect(),
        // which completely bypasses custom createSocket(host, port) overrides!
        val transportSocket: Socket = try {
            val raw = Socket()
            raw.tcpNoDelay = true
            raw.keepAlive = true
            if (!protectSocket(raw)) {
                AppLogger.w(TAG, "VpnService.protect(socket) returned false (normal before TUN starts)")
            }
            AppLogger.i(TAG, "TCP connecting to $effectiveHost:${profile.port}...")
            raw.connect(InetSocketAddress(effectiveHost, profile.port), 15_000)
            raw.soTimeout = 20_000
            rawSocket = raw
            AppLogger.i(TAG, "TCP connected to $effectiveHost:${profile.port}")

            val secured: Socket = if (profile.tlsEnabled) {
                wrapTls(raw, effectiveHost, profile.port, effectiveSni, profile.alpn)
            } else {
                AppLogger.i(TAG, "Using plain TCP transport for Direct SSH")
                raw
            }

            val rawPayload = profile.customPayload?.trim()
            if (!rawPayload.isNullOrEmpty()) {
                sendAndVerifyPayload(secured, rawPayload, effectiveHost, profile.port, effectiveSni)
            }

            // Clear read timeout before handing stream to long-lived SSH relay
            secured.soTimeout = 0
            raw.soTimeout = 0
            secured
        } catch (e: Exception) {
            close()
            throw java.io.IOException(SshTunnelHelpers.friendlyErrorMessage(e), e)
        }

        // Bridge the already-secured transportSocket to sshj over a 1-shot loopback TCP socket.
        // This guarantees sshj ALWAYS speaks over the encrypted TLS/Payload pipe.
        val localRelay = ServerSocket()
        localRelay.reuseAddress = true
        localRelay.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 1)
        val localPort = localRelay.localPort
        relayServer = localRelay

        val relayThread = Thread({
            try {
                val localSock = localRelay.accept()
                localSock.tcpNoDelay = true
                relayClient = localSock
                runCatching { localRelay.close() }

                val tUp = Thread({
                    pipeStreams(localSock.inputStream, transportSocket.outputStream)
                    runCatching { transportSocket.close() }
                }, "ssh-relay-up").apply { isDaemon = true; start() }

                pipeStreams(transportSocket.inputStream, localSock.outputStream)
                runCatching { localSock.close() }
                runCatching { tUp.join(500L) }
            } catch (e: Exception) {
                if (isConnected.get()) {
                    AppLogger.w(TAG, "SSH transport relay ended: ${e.message}")
                }
                runCatching { transportSocket.close() }
                runCatching { localRelay.close() }
            }
        }, "ssh-relay-accept").apply {
            isDaemon = true
            start()
        }

        val client = SSHClient(DefaultConfig())
        client.connectTimeout = 15_000
        client.timeout = 20_000

        var hostKeyMismatch: HostKeyMismatchException? = null

        // Real TOFU (Trust-On-First-Use) / Host-Key Pinning Verifier
        client.addHostKeyVerifier(object : HostKeyVerifier {
            override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
                val sha256 = MessageDigest.getInstance("SHA-256").digest(key.encoded)
                val fingerprint = "SHA256:" + android.util.Base64.encodeToString(sha256, android.util.Base64.NO_WRAP).trimEnd('=')
                AppLogger.i(TAG, "Host key received for $effectiveHost: algorithm=${key.algorithm}, fingerprint=$fingerprint")

                val pinned = profile.sshHostKeyFingerprint
                if (pinned.isNullOrBlank()) {
                    AppLogger.i(TAG, "TOFU: Recording new SSH host key fingerprint: $fingerprint")
                    onHostKeyTofu?.invoke(profile, fingerprint)
                    return true
                } else if (pinned == fingerprint) {
                    AppLogger.i(TAG, "SSH host key verified: matches pinned fingerprint")
                    return true
                } else {
                    AppLogger.e(TAG, "CRITICAL: SSH host key mismatch! Pinned=$pinned, Received=$fingerprint")
                    val mismatch = HostKeyMismatchException(
                        serverName = profile.name,
                        host = effectiveHost,
                        expectedFingerprint = pinned,
                        actualFingerprint = fingerprint,
                        profile = profile
                    )
                    hostKeyMismatch = mismatch
                    return false
                }
            }

            override fun findExistingAlgorithms(hostname: String, port: Int): MutableList<String> {
                return mutableListOf()
            }
        })

        AppLogger.i(TAG, "Exchanging SSH handshake over $modeLabel pipe...")
        try {
            client.connect("127.0.0.1", localPort)
            sshClient = client
        } catch (e: Exception) {
            relayThread.interrupt()
            close()
            hostKeyMismatch?.let { throw it }
            throw java.io.IOException(SshTunnelHelpers.friendlyErrorMessage(e), e)
        }

        // Authenticate
        try {
            when (profile.authType) {
                AuthType.PASSWORD -> {
                    AppLogger.i(TAG, "Authenticating via password for user '${profile.sshUser}'...")
                    client.authPassword(profile.sshUser, profile.password ?: "")
                }
                AuthType.PRIVATE_KEY -> {
                    AppLogger.i(TAG, "Authenticating via private key for user '${profile.sshUser}'...")
                    val keyText = profile.privateKey?.trim()
                    if (keyText.isNullOrBlank()) {
                        throw IllegalArgumentException("Private key is empty")
                    }
                    val keyProvider: KeyProvider = if (!profile.privateKeyPassphrase.isNullOrEmpty()) {
                        client.loadKeys(keyText, null, net.schmizz.sshj.userauth.password.PasswordUtils.createOneOff(profile.privateKeyPassphrase.toCharArray()))
                    } else {
                        client.loadKeys(keyText, null, null)
                    }
                    client.authPublickey(profile.sshUser, keyProvider)
                }
            }
        } catch (e: Exception) {
            close()
            throw java.io.IOException(SshTunnelHelpers.friendlyErrorMessage(e), e)
        }

        if (!client.isAuthenticated) {
            close()
            throw IllegalStateException("SSH authentication failed for user '${profile.sshUser}'")
        }
        AppLogger.i(TAG, "SSH authentication successful!")

        try {
            client.connection?.keepAlive?.keepAliveInterval = settings.sshKeepAliveIntervalSeconds.coerceAtLeast(10)
        } catch (_: Exception) {}

        // Start Local SOCKS5 Bridge synchronously so it is ready before TUN establishes
        val bridge = LocalSocks5Bridge(
            port = settings.socksPort,
            sshClientProvider = { sshClient }
        )
        val bound = bridge.start()
        if (!bound) {
            bridge.close()
            close()
            throw java.io.IOException("Could not bind local SOCKS5 bridge on 127.0.0.1:${settings.socksPort}")
        }
        socksBridge = bridge

        isConnected.set(true)
        AppLogger.i(TAG, "$modeLabel tunnel established (SOCKS5 on 127.0.0.1:${settings.socksPort})")

        startKeepAlive(settings.sshKeepAliveIntervalSeconds)
    }

    private fun wrapTls(raw: Socket, host: String, port: Int, sni: String, alpn: String): Socket {
        AppLogger.i(TAG, "Starting TLS handshake...")
        val sslContext = createSslContext(allowInsecure = true)
        val sniCandidate = sni.ifBlank { host }
        val peerHost = if (!SshTunnelHelpers.isIpLiteral(sniCandidate)) sniCandidate else host

        val tls = sslContext.socketFactory.createSocket(
            raw,
            peerHost,
            port,
            true
        ) as SSLSocket

        tls.useClientMode = true
        tls.tcpNoDelay = true
        tls.soTimeout = 20_000

        val sslParams = tls.sslParameters
        if (!SshTunnelHelpers.isIpLiteral(sniCandidate)) {
            try {
                sslParams.serverNames = listOf(SNIHostName(sniCandidate))
                AppLogger.i(TAG, "TLS SNI set to: $sniCandidate")
            } catch (e: Exception) {
                AppLogger.w(TAG, "Skipped invalid SNI '$sniCandidate': ${e.message}")
            }
        } else {
            AppLogger.i(TAG, "Host/SNI '$sniCandidate' is an IP literal; omitting SNI (RFC 6066)")
        }

        val alpnValue = alpn.trim()
        if (alpnValue.isNotEmpty() && !alpnValue.equals("none", ignoreCase = true)) {
            try {
                sslParams.applicationProtocols = alpnValue.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toTypedArray()
                AppLogger.i(TAG, "TLS ALPN set to: $alpnValue")
            } catch (e: Exception) {
                AppLogger.w(TAG, "ALPN not supported on this runtime: ${e.message}")
            }
        }

        tls.sslParameters = sslParams
        tls.startHandshake()
        AppLogger.i(TAG, "TLS handshake OK (${tls.session.protocol} / ${tls.session.cipherSuite})")
        sslSocket = tls
        return tls
    }

    private fun sendAndVerifyPayload(
        socket: Socket,
        template: String,
        host: String,
        port: Int,
        sni: String
    ) {
        val chunks = SshTunnelHelpers.expandPayload(template, host, port, sni)
        val out = socket.outputStream
        AppLogger.i(TAG, "Sending HTTP payload (${chunks.size} chunk(s))...")
        chunks.forEachIndexed { idx, chunk ->
            out.write(chunk.toByteArray(Charsets.UTF_8))
            out.flush()
            if (idx < chunks.lastIndex) {
                Thread.sleep(120L)
            }
        }

        val input = socket.inputStream
        val statusLine = readHeaderLine(input)
        AppLogger.i(TAG, "Payload response: $statusLine")
        if (!statusLine.startsWith("SSH-")) {
            if (!SshTunnelHelpers.isHttpUpgradeAccepted(statusLine)) {
                throw java.io.IOException("HTTP payload rejected by server: ${statusLine.ifBlank { "empty response" }}")
            }
            var headerCount = 0
            while (headerCount < 64) {
                val line = readHeaderLine(input)
                if (line.isEmpty()) break
                headerCount++
            }
        }
    }

    private fun readHeaderLine(input: InputStream): String {
        val sb = StringBuilder()
        var b: Int
        while (sb.length < 2048) {
            b = input.read()
            if (b == -1) break
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    private fun pipeStreams(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(8192)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                output.flush()
            }
        } catch (_: Exception) {
        }
    }

    private fun startKeepAlive(intervalSeconds: Int) {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch(Dispatchers.IO) {
            val interval = if (intervalSeconds > 0) intervalSeconds * 1000L else 15000L
            while (isActive && isConnected.get()) {
                delay(interval)
                val client = sshClient
                if (client != null && client.isConnected) {
                    try {
                        client.connection?.sendGlobalRequest("keepalive@openssh.com", true, ByteArray(0))
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "Keepalive ping failed: ${e.message}")
                        if (isConnected.get()) {
                            onConnectionLost()
                            break
                        }
                    }
                } else if (isConnected.get()) {
                    AppLogger.w(TAG, "SSH client connection lost")
                    onConnectionLost()
                    break
                }
            }
        }
    }

    private fun createSslContext(allowInsecure: Boolean): SSLContext {
        val sslContext = SSLContext.getInstance("TLS")
        if (allowInsecure) {
            val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            })
            sslContext.init(null, trustAllCerts, SecureRandom())
        } else {
            sslContext.init(null, null, null)
        }
        return sslContext
    }

    override fun close() {
        isConnected.set(false)
        keepAliveJob?.cancel()
        keepAliveJob = null

        runCatching { socksBridge?.close() }
        socksBridge = null

        runCatching { sshClient?.disconnect() }
        sshClient = null

        runCatching { relayClient?.close() }
        relayClient = null

        runCatching { relayServer?.close() }
        relayServer = null

        runCatching { sslSocket?.close() }
        sslSocket = null

        runCatching { rawSocket?.close() }
        rawSocket = null

        AppLogger.i(TAG, "SSH/TLS Tunnel closed")
    }

    companion object {
        private const val TAG = "SshTlsTunnelManager"
    }
}
