package com.rafiullah.rafinet.core.tunnel.wireguard

import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.wireguard.config.Config
import com.wireguard.config.InetAddresses
import com.wireguard.config.InetNetwork
import com.wireguard.config.Interface
import com.wireguard.config.Peer
import com.wireguard.crypto.KeyPair
import java.io.BufferedReader
import java.io.StringReader
import java.util.UUID

object WireGuardConfigHelper {

    fun generateKeyPair(): Pair<String, String> {
        val keyPair = KeyPair()
        return Pair(keyPair.privateKey.toBase64(), keyPair.publicKey.toBase64())
    }

    fun parseConf(confText: String, profileName: String = "WireGuard Server"): ServerProfile {
        var privateKey: String? = null
        var address = "10.0.0.2/32"
        var dns = "1.1.1.1, 1.0.0.1"
        var mtu = 1280

        var peerPublicKey: String? = null
        var endpoint: String? = null
        var allowedIps = "0.0.0.0/0, ::/0"
        var presharedKey: String? = null
        var keepalive = 25

        var currentSection = ""
        val reader = BufferedReader(StringReader(confText))
        var line: String? = reader.readLine()

        while (line != null) {
            val trimmed = line.trim()
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                currentSection = trimmed.substring(1, trimmed.length - 1).lowercase()
            } else if (trimmed.contains("=") && !trimmed.startsWith("#")) {
                val parts = trimmed.split("=", limit = 2)
                val key = parts[0].trim().lowercase()
                val value = parts[1].trim()

                when (currentSection) {
                    "interface" -> {
                        when (key) {
                            "privatekey" -> privateKey = value
                            "address" -> address = value
                            "dns" -> dns = value
                            "mtu" -> mtu = value.toIntOrNull() ?: 1280
                        }
                    }
                    "peer" -> {
                        when (key) {
                            "publickey" -> peerPublicKey = value
                            "endpoint" -> endpoint = value
                            "allowedips" -> allowedIps = value
                            "presharedkey" -> presharedKey = value
                            "persistentkeepalive" -> keepalive = value.toIntOrNull() ?: 25
                        }
                    }
                }
            }
            line = reader.readLine()
        }

        val hostAndPort = endpoint?.split(":") ?: listOf("127.0.0.1", "51820")
        val host = hostAndPort.getOrNull(0) ?: "127.0.0.1"
        val port = hostAndPort.getOrNull(1)?.toIntOrNull() ?: 51820

        return ServerProfile(
            id = UUID.randomUUID().toString(),
            name = profileName,
            host = host,
            port = port,
            protocol = TunnelProtocol.WIREGUARD,
            wgPrivateKey = privateKey,
            wgInterfaceAddress = address,
            wgInterfaceDns = dns,
            wgInterfaceMtu = mtu,
            wgPublicKey = peerPublicKey,
            wgPeerEndpoint = endpoint ?: "$host:$port",
            wgPeerAllowedIps = allowedIps,
            wgPresharedKey = presharedKey,
            wgPeerPersistentKeepalive = keepalive
        )
    }

    fun fromConf(confText: String): ServerProfile? {
        return try {
            parseConf(confText)
        } catch (_: Exception) {
            null
        }
    }

    fun toConf(profile: ServerProfile): String {
        val sb = StringBuilder()
        sb.append("[Interface]\n")
        profile.wgPrivateKey?.let { sb.append("PrivateKey = $it\n") }
        sb.append("Address = ${profile.wgInterfaceAddress}\n")
        sb.append("DNS = ${profile.wgInterfaceDns}\n")
        sb.append("MTU = ${profile.wgInterfaceMtu}\n\n")

        sb.append("[Peer]\n")
        profile.wgPublicKey?.let { sb.append("PublicKey = $it\n") }
        profile.wgPeerEndpoint?.let { sb.append("Endpoint = $it\n") }
        sb.append("AllowedIPs = ${profile.wgPeerAllowedIps}\n")
        profile.wgPresharedKey?.let { sb.append("PresharedKey = $it\n") }
        sb.append("PersistentKeepalive = ${profile.wgPeerPersistentKeepalive}\n")

        return sb.toString()
    }

    fun generateValidKeyPair(): Pair<String, String> {
        val keyPair = KeyPair()
        return Pair(keyPair.privateKey.toBase64(), keyPair.publicKey.toBase64())
    }

    fun toWireGuardConfig(profile: ServerProfile): Config {
        val interfaceBuilder = Interface.Builder()
        try {
            profile.wgPrivateKey?.let {
                if (it.isNotBlank()) {
                    interfaceBuilder.parsePrivateKey(it)
                }
            }
        } catch (e: Exception) {
            AppLogger.e("WireGuardConfig", "Invalid private key: ${e.message}")
            // Fallback to a dummy key to prevent crash, or rethrow? 
            // The caller handles exceptions.
            throw e
        }

        (profile.wgInterfaceAddress ?: "10.0.0.2/32").split(",").forEach { addr ->
            val clean = addr.trim()
            if (clean.isNotEmpty()) {
                try {
                    interfaceBuilder.addAddress(InetNetwork.parse(clean))
                } catch (_: Exception) {}
            }
        }

        (profile.wgInterfaceDns ?: "1.1.1.1").split(",").forEach { dns ->
            val clean = dns.trim()
            if (clean.isNotEmpty()) {
                try {
                    interfaceBuilder.addDnsServer(InetAddresses.parse(clean))
                } catch (_: Exception) {}
            }
        }

        interfaceBuilder.setMtu(profile.wgInterfaceMtu.coerceAtLeast(1280))

        val peerBuilder = Peer.Builder()
        try {
            profile.wgPublicKey?.let {
                if (it.isNotBlank()) {
                    peerBuilder.parsePublicKey(it)
                }
            }
        } catch (e: Exception) {
            AppLogger.e("WireGuardConfig", "Invalid peer public key: ${e.message}")
            throw e
        }

        profile.wgPeerEndpoint?.let {
            try {
                peerBuilder.parseEndpoint(it)
            } catch (_: Exception) {}
        }

        (profile.wgPeerAllowedIps ?: "0.0.0.0/0, ::/0").split(",").forEach { allowedIp ->
            val clean = allowedIp.trim()
            if (clean.isNotEmpty()) {
                try {
                    peerBuilder.addAllowedIp(InetNetwork.parse(clean))
                } catch (_: Exception) {}
            }
        }

        profile.wgPresharedKey?.let {
            if (it.isNotBlank()) {
                try {
                    peerBuilder.parsePreSharedKey(it)
                } catch (_: Exception) {}
            }
        }

        if (profile.wgPeerPersistentKeepalive > 0) {
            peerBuilder.setPersistentKeepalive(profile.wgPeerPersistentKeepalive)
        }

        return Config.Builder()
            .setInterface(interfaceBuilder.build())
            .addPeer(peerBuilder.build())
            .build()
    }
}
