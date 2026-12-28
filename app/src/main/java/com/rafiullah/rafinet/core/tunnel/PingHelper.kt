package com.rafiullah.rafinet.core.tunnel

import com.rafiullah.rafinet.core.model.ServerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

object PingHelper {

    suspend fun pingServer(profile: ServerProfile, timeoutMs: Int = 3000): Long = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val socket = Socket()
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(profile.host, profile.port), timeoutMs)

            if (profile.tlsEnabled) {
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, null, null)
                val tls = sslContext.socketFactory.createSocket(socket, profile.host, profile.port, true) as SSLSocket
                val params = tls.sslParameters
                val sni = profile.sni.ifBlank { profile.host }
                if (!SshTunnelHelpers.isIpLiteral(sni)) {
                    try {
                        params.serverNames = listOf(SNIHostName(sni))
                    } catch (_: Exception) {}
                }
                tls.sslParameters = params
                tls.soTimeout = timeoutMs
                tls.startHandshake()
                tls.close()
            } else {
                socket.close()
            }

            System.currentTimeMillis() - start
        } catch (_: Exception) {
            -1L // Unreachable
        }
    }

    suspend fun pingAllServers(profiles: List<ServerProfile>): Map<String, Long> = coroutineScope {
        val deferredList = profiles.map { profile ->
            async {
                val latency = pingServer(profile)
                profile.id to latency
            }
        }
        deferredList.awaitAll().toMap()
    }
}
