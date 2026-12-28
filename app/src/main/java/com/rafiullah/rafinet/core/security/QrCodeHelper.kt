package com.rafiullah.rafinet.core.security

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.rafiullah.rafinet.core.model.AuthType
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.tunnel.wireguard.WireGuardConfigHelper
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.Base64
import java.util.UUID

object QrCodeHelper {

    fun profileToUri(profile: ServerProfile): String {
        val json = JSONObject().apply {
            put("id", profile.id)
            put("name", profile.name)
            put("host", profile.host)
            put("port", profile.port)
            put("protocol", profile.protocol.name)
            put("user", profile.sshUser)
            put("authType", profile.authType.name)
            put("password", profile.password ?: "")
            put("privateKey", profile.privateKey ?: "")
            put("passphrase", profile.privateKeyPassphrase ?: "")
            put("tls", profile.tlsEnabled)
            put("sni", profile.sni)
            put("alpn", profile.alpn)
            put("country", profile.countryCode)
            put("payload", profile.customPayload ?: "")
            put("sshHostKeyFingerprint", profile.sshHostKeyFingerprint ?: "")

            // WireGuard
            put("wgPrivateKey", profile.wgPrivateKey ?: "")
            put("wgAddress", profile.wgInterfaceAddress)
            put("wgDns", profile.wgInterfaceDns)
            put("wgMtu", profile.wgInterfaceMtu)
            put("wgPeerPublicKey", profile.wgPublicKey ?: "")
            put("wgPeerEndpoint", profile.wgPeerEndpoint ?: "")
            put("wgAllowedIps", profile.wgPeerAllowedIps)
            put("wgPresharedKey", profile.wgPresharedKey ?: "")
            put("wgKeepalive", profile.wgPeerPersistentKeepalive)

            // Proxy
            put("proxyUser", profile.proxyUsername ?: "")
            put("proxyPass", profile.proxyPassword ?: "")
            put("proxyUdp", profile.proxySupportsUdp)

            // V2Ray
            put("v2rayType", profile.v2rayType)
            put("v2rayUuid", profile.v2rayUuid ?: "")
            put("v2rayAlterId", profile.v2rayAlterId)
            put("v2raySecurity", profile.v2raySecurity)
            put("v2rayNetwork", profile.v2rayNetwork)
            put("v2rayWsPath", profile.v2rayWsPath)
            put("v2rayHostHeader", profile.v2rayHostHeader)
            put("v2rayFingerprint", profile.v2rayFingerprint)
            put("v2rayPublicKey", profile.v2rayPublicKey)
            put("v2rayShortId", profile.v2rayShortId)
            put("v2rayFlow", profile.v2rayFlow)
            put("v2rayMethod", profile.v2rayMethod)
            put("v2rayTls", profile.v2rayTls)
            put("v2rayReality", profile.v2rayReality)
        }
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toString().toByteArray(Charsets.UTF_8))
        return "rafinet://$encoded"
    }

    fun exportProfilesToJson(profiles: List<ServerProfile>, includeSecrets: Boolean = false): String {
        val array = JSONArray()
        for (profile in profiles) {
            val obj = JSONObject().apply {
                put("id", profile.id)
                put("name", profile.name)
                put("host", profile.host)
                put("port", profile.port)
                put("protocol", profile.protocol.name)
                put("countryCode", profile.countryCode)
                put("sshUser", profile.sshUser)
                put("authType", profile.authType.name)
                put("tlsEnabled", profile.tlsEnabled)
                put("sni", profile.sni)
                put("alpn", profile.alpn)
                put("customPayload", profile.customPayload ?: "")
                put("sshHostKeyFingerprint", profile.sshHostKeyFingerprint ?: "")
                put("wgInterfaceAddress", profile.wgInterfaceAddress)
                put("wgInterfaceDns", profile.wgInterfaceDns)
                put("wgInterfaceMtu", profile.wgInterfaceMtu)
                put("wgPeerEndpoint", profile.wgPeerEndpoint ?: "")
                put("wgPeerAllowedIps", profile.wgPeerAllowedIps)
                put("wgPeerPersistentKeepalive", profile.wgPeerPersistentKeepalive)

                // V2Ray metadata
                put("v2rayType", profile.v2rayType)
                put("v2rayAlterId", profile.v2rayAlterId)
                put("v2raySecurity", profile.v2raySecurity)
                put("v2rayNetwork", profile.v2rayNetwork)
                put("v2rayWsPath", profile.v2rayWsPath)
                put("v2rayHostHeader", profile.v2rayHostHeader)
                put("v2rayFingerprint", profile.v2rayFingerprint)
                put("v2rayPublicKey", profile.v2rayPublicKey)
                put("v2rayShortId", profile.v2rayShortId)
                put("v2rayFlow", profile.v2rayFlow)
                put("v2rayMethod", profile.v2rayMethod)
                put("v2rayTls", profile.v2rayTls)
                put("v2rayReality", profile.v2rayReality)

                if (includeSecrets) {
                    put("password", profile.password ?: "")
                    put("privateKey", profile.privateKey ?: "")
                    put("privateKeyPassphrase", profile.privateKeyPassphrase ?: "")
                    put("wgPrivateKey", profile.wgPrivateKey ?: "")
                    put("wgPublicKey", profile.wgPublicKey ?: "")
                    put("wgPresharedKey", profile.wgPresharedKey ?: "")
                    put("proxyUsername", profile.proxyUsername ?: "")
                    put("proxyPassword", profile.proxyPassword ?: "")
                    put("v2rayUuid", profile.v2rayUuid ?: "")
                } else {
                    put("password", "")
                    put("privateKey", "")
                    put("wgPrivateKey", "")
                    put("wgPublicKey", profile.wgPublicKey ?: "")
                    put("proxyUsername", profile.proxyUsername ?: "")
                    put("proxyPassword", "")
                    put("v2rayUuid", "")
                }
            }
            array.put(obj)
        }
        return array.toString(2)
    }

    fun parseUriToProfile(input: String): ServerProfile? {
        val trimmed = input.trim()

        if (trimmed.contains("[Interface]") && trimmed.contains("[Peer]")) {
            return WireGuardConfigHelper.parseConf(trimmed)
        }

        // SOCKS5 or HTTP/HTTPS proxy URI
        if (trimmed.startsWith("socks5://") || trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            try {
                val uri = URI(trimmed)
                val isSocks = trimmed.startsWith("socks5://")
                val isHttps = trimmed.startsWith("https://")
                val userInfo = uri.userInfo?.split(":")
                val user = userInfo?.getOrNull(0)
                val pass = userInfo?.getOrNull(1)

                return ServerProfile(
                    id = UUID.randomUUID().toString(),
                    name = "${if (isSocks) "SOCKS5" else "HTTP"} ${uri.host}",
                    host = uri.host ?: "127.0.0.1",
                    port = if (uri.port != -1) uri.port else (if (isSocks) 1080 else (if (isHttps) 443 else 8080)),
                    protocol = if (isSocks) TunnelProtocol.SOCKS5 else TunnelProtocol.HTTP_PROXY,
                    proxyUsername = user,
                    proxyPassword = pass,
                    proxySupportsUdp = isSocks,
                    tlsEnabled = isHttps
                )
            } catch (_: Exception) {}
        }

        // VMess format: vmess://<base64 json>
        if (trimmed.startsWith("vmess://")) {
            try {
                val decoded = decodeFlexibleBase64(trimmed.removePrefix("vmess://"))
                val json = JSONObject(decoded)
                val name = json.optString("ps", "VMess Server").ifBlank { "VMess Server" }
                val host = json.optString("add", "").ifBlank { return null }
                val port = json.opt("port")?.toString()?.toIntOrNull() ?: 443
                val uuid = json.optString("id", "").ifBlank { null }
                val alterId = json.opt("aid")?.toString()?.toIntOrNull() ?: 0
                val security = json.optString("scy", "auto").ifBlank { "auto" }
                val net = json.optString("net", "tcp").ifBlank { "tcp" }
                val wsPath = json.optString("path", "")
                val hostHeader = json.optString("host", "")
                val tls = json.optString("tls", "").equals("tls", ignoreCase = true)
                val sni = json.optString("sni", hostHeader)
                val alpn = json.optString("alpn", "")
                val fp = json.optString("fp", "")

                return ServerProfile(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    host = host,
                    port = port,
                    protocol = TunnelProtocol.V2RAY,
                    tlsEnabled = tls,
                    sni = sni,
                    alpn = alpn,
                    countryCode = "V2R",
                    v2rayType = "VMESS",
                    v2rayUuid = uuid,
                    v2rayAlterId = alterId,
                    v2raySecurity = security,
                    v2rayNetwork = net,
                    v2rayWsPath = wsPath,
                    v2rayHostHeader = hostHeader,
                    v2rayFingerprint = fp,
                    v2rayTls = tls
                )
            } catch (_: Exception) {}
        }

        // VLESS or Trojan: vless://uuid@host:port?params#name | trojan://pass@host:port?params#name
        if (trimmed.startsWith("vless://") || trimmed.startsWith("trojan://")) {
            try {
                val isVless = trimmed.startsWith("vless://")
                val uri = URI(trimmed)
                val host = uri.host ?: return null
                val port = if (uri.port != -1) uri.port else 443
                val secret = uri.userInfo?.let { URLDecoder.decode(it, "UTF-8") }?.takeIf { it.isNotBlank() }
                val params = parseQueryParams(uri.rawQuery)
                val defaultName = "${if (isVless) "VLESS" else "Trojan"} $host"
                val fragment = uri.rawFragment?.let { URLDecoder.decode(it, "UTF-8") }?.ifBlank { defaultName } ?: defaultName

                val security = params["security"].orEmpty().lowercase()
                val isReality = security == "reality"
                val isTls = security == "tls" || isReality || (!isVless && security.isBlank())
                val net = params["type"].orEmpty().ifBlank { "tcp" }.lowercase()
                val sni = params["sni"].orEmpty().ifBlank { params["peer"].orEmpty() }
                val hostHeader = params["host"].orEmpty()
                val path = params["path"].orEmpty().ifBlank { params["serviceName"].orEmpty() }
                val fp = params["fp"].orEmpty()
                val pbk = params["pbk"].orEmpty()
                val sid = params["sid"].orEmpty()
                val flow = params["flow"].orEmpty()
                val alpn = params["alpn"].orEmpty()

                return ServerProfile(
                    id = UUID.randomUUID().toString(),
                    name = fragment,
                    host = host,
                    port = port,
                    protocol = TunnelProtocol.V2RAY,
                    tlsEnabled = isTls,
                    sni = sni,
                    alpn = alpn,
                    countryCode = "V2R",
                    v2rayType = if (isVless) "VLESS" else "TROJAN",
                    v2rayUuid = secret,
                    v2rayNetwork = net,
                    v2rayWsPath = path,
                    v2rayHostHeader = hostHeader,
                    v2rayFingerprint = fp,
                    v2rayPublicKey = pbk,
                    v2rayShortId = sid,
                    v2rayFlow = flow,
                    v2rayTls = isTls,
                    v2rayReality = isReality
                )
            } catch (_: Exception) {}
        }

        // Shadowsocks: ss://base64(method:pass)@host:port#name OR ss://base64(method:pass@host:port)#name
        if (trimmed.startsWith("ss://")) {
            try {
                val clean = trimmed.removePrefix("ss://")
                val tagIndex = clean.indexOf('#')
                val name = if (tagIndex != -1) URLDecoder.decode(clean.substring(tagIndex + 1), "UTF-8").ifBlank { "Shadowsocks" } else "Shadowsocks"
                val body = if (tagIndex != -1) clean.substring(0, tagIndex) else clean
                val queryStripped = body.substringBefore('?')

                val (methodPass, hostPort) = if (queryStripped.contains('@')) {
                    val left = queryStripped.substringBefore('@')
                    val right = queryStripped.substringAfter('@')
                    val decodedLeft = if (left.contains(':')) left else runCatching { decodeFlexibleBase64(left) }.getOrDefault(left)
                    decodedLeft to right
                } else {
                    val decodedAll = decodeFlexibleBase64(queryStripped)
                    decodedAll.substringBefore('@') to decodedAll.substringAfter('@')
                }

                val method = methodPass.substringBefore(':', "aes-256-gcm").ifBlank { "aes-256-gcm" }
                val password = methodPass.substringAfter(':', "").takeIf { it.isNotBlank() }
                val host = hostPort.substringBefore(':').trim('[', ']')
                val port = hostPort.substringAfterLast(':').toIntOrNull() ?: 8388
                if (host.isBlank()) return null

                return ServerProfile(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    host = host,
                    port = port,
                    protocol = TunnelProtocol.V2RAY,
                    tlsEnabled = false,
                    countryCode = "SS",
                    v2rayType = "SHADOWSOCKS",
                    v2rayMethod = method,
                    v2rayUuid = password,
                    v2rayNetwork = "tcp",
                    v2rayTls = false
                )
            } catch (_: Exception) {}
        }

        return try {
            val rawJson = when {
                trimmed.startsWith("rafinet://") -> decodeFlexibleBase64(trimmed.removePrefix("rafinet://"))
                trimmed.startsWith("stunnel://") -> decodeFlexibleBase64(trimmed.removePrefix("stunnel://"))
                else -> trimmed
            }

            val json = if (rawJson.startsWith("[")) {
                val arr = JSONArray(rawJson)
                if (arr.length() > 0) arr.getJSONObject(0) else return null
            } else {
                JSONObject(rawJson)
            }

            parseProfileFromJsonObject(json)
        } catch (_: Exception) {
            null
        }
    }

    fun parseProfileFromJsonObject(json: JSONObject, isOfficial: Boolean = false): ServerProfile {
        val protocol = try {
            TunnelProtocol.valueOf(json.optString("protocol", "SSH_TLS").uppercase())
        } catch (_: Exception) {
            TunnelProtocol.SSH_TLS
        }

        return ServerProfile(
            id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = json.optString("name", "Imported Profile"),
            host = json.optString("host", "127.0.0.1"),
            port = json.optInt("port", if (protocol == TunnelProtocol.WIREGUARD) 51820 else 443),
            protocol = protocol,
            sshUser = json.optString("user", json.optString("sshUser", "root")),
            authType = try {
                AuthType.valueOf(json.optString("authType", "PASSWORD").uppercase())
            } catch (_: Exception) {
                AuthType.PASSWORD
            },
            password = json.optString("password").takeIf { it.isNotBlank() },
            privateKey = json.optString("privateKey").takeIf { it.isNotBlank() },
            privateKeyPassphrase = json.optString("passphrase", json.optString("privateKeyPassphrase", "")).takeIf { it.isNotBlank() },
            tlsEnabled = json.optBoolean("tls", json.optBoolean("tlsEnabled", protocol != TunnelProtocol.SOCKS5 && protocol != TunnelProtocol.SOCKS4)),
            sni = json.optString("sni", ""),
            alpn = json.optString("alpn", ""),
            countryCode = json.optString("country", json.optString("countryCode", "VPS")),
            customPayload = json.optString("payload", json.optString("customPayload", "")).takeIf { it.isNotBlank() },
            sshHostKeyFingerprint = json.optString("sshHostKeyFingerprint").takeIf { it.isNotBlank() },

            // WireGuard
            wgPrivateKey = json.optString("wgPrivateKey").takeIf { it.isNotBlank() },
            wgInterfaceAddress = json.optString("wgAddress", json.optString("wgInterfaceAddress", "10.0.0.2/32")),
            wgInterfaceDns = json.optString("wgDns", json.optString("wgInterfaceDns", "1.1.1.1")),
            wgInterfaceMtu = json.optInt("wgMtu", json.optInt("wgInterfaceMtu", 1420)),
            wgPublicKey = json.optString("wgPeerPublicKey", json.optString("wgPublicKey", "")).takeIf { it.isNotBlank() },
            wgPeerEndpoint = json.optString("wgPeerEndpoint").takeIf { it.isNotBlank() },
            wgPeerAllowedIps = json.optString("wgAllowedIps", json.optString("wgPeerAllowedIps", "0.0.0.0/0, ::/0")),
            wgPresharedKey = json.optString("wgPresharedKey").takeIf { it.isNotBlank() },
            wgPeerPersistentKeepalive = json.optInt("wgKeepalive", json.optInt("wgPeerPersistentKeepalive", 25)),

            // Proxy
            proxyType = json.optString("proxyType", "SOCKS5"),
            proxyUsername = json.optString("proxyUser", json.optString("proxyUsername", "")).takeIf { it.isNotBlank() },
            proxyPassword = json.optString("proxyPass", json.optString("proxyPassword", "")).takeIf { it.isNotBlank() },
            proxySupportsUdp = json.optBoolean("proxyUdp", json.optBoolean("proxySupportsUdp", protocol == TunnelProtocol.SOCKS5)),

            // Official flag
            isOfficial = isOfficial || json.optBoolean("isOfficial", false),

            // V2Ray
            v2rayType = json.optString("v2rayType", "VMESS"),
            v2rayUuid = json.optString("v2rayUuid").takeIf { it.isNotBlank() },
            v2rayAlterId = json.optInt("v2rayAlterId", 0),
            v2raySecurity = json.optString("v2raySecurity", "auto"),
            v2rayNetwork = json.optString("v2rayNetwork", "tcp"),
            v2rayWsPath = json.optString("v2rayWsPath", ""),
            v2rayHostHeader = json.optString("v2rayHostHeader", ""),
            v2rayFingerprint = json.optString("v2rayFingerprint", ""),
            v2rayPublicKey = json.optString("v2rayPublicKey", ""),
            v2rayShortId = json.optString("v2rayShortId", ""),
            v2rayFlow = json.optString("v2rayFlow", ""),
            v2rayMethod = json.optString("v2rayMethod", "aes-256-gcm"),
            v2rayTls = json.optBoolean("v2rayTls", true),
            v2rayReality = json.optBoolean("v2rayReality", false)
        )
    }

    private fun decodeFlexibleBase64(input: String): String {
        val clean = input.trim().replace("\n", "").replace("\r", "")
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        return try {
            String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8)
        } catch (_: Exception) {
            String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
        }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault(pair.substring(0, idx))
                val value = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault(pair.substring(idx + 1))
                map[key] = value
            }
        }
        return map
    }

    fun generateQrBitmap(content: String, size: Int = 512): Bitmap? {
        return try {
            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bitmap.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }
}
