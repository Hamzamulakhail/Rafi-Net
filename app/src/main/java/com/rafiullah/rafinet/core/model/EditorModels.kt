package com.rafiullah.rafinet.core.model

import java.io.Serializable

enum class Level1Protocol(val displayName: String, val description: String) {
    SSH("SSH", "Secure Shell encrypted tunnel (Direct, TLS, SNI, Payload)"),
    WIREGUARD("WireGuard", "Modern high-performance kernel VPN"),
    PROXY("Proxy", "SOCKS5, SOCKS4, HTTP, HTTPS & HTTP CONNECT proxies"),
    V2RAY("V2Ray", "VMess, VLESS, Trojan & Shadowsocks encrypted proxy")
}

enum class V2RayType(val displayName: String, val description: String, val defaultPort: Int) {
    VMESS("VMess", "V2Ray VMess encrypted transport", 443),
    VLESS("VLESS", "Lightweight VLESS (TLS / Reality / Vision)", 443),
    TROJAN("Trojan", "Trojan-over-TLS protocol (direct Kotlin engine supported)", 443),
    SHADOWSOCKS("Shadowsocks", "Shadowsocks AEAD encrypted proxy", 8388)
}

enum class SshType(val displayName: String, val description: String, val defaultPort: Int) {
    DIRECT_SSH("Direct SSH", "Standard encrypted SSH tunnel on port 22", 22),
    SSH_SSL_STUNNEL("SSH + SSL/TLS (Stunnel)", "SSH wrapped inside TLS/SSL proxy", 443),
    SSH_SNI("SSH + SNI", "SSH-TLS with custom Server Name Indication fronting", 443),
    SSH_HTTP_PAYLOAD("SSH + HTTP Payload", "HTTP Upgrade / Custom header injection proxy", 80),
    SSH_PROXY_CHAIN("SSH + Proxy chain", "Route SSH through an upstream forward proxy", 443)
}

enum class ProxyType(val displayName: String, val description: String, val defaultPort: Int) {
    SOCKS5("SOCKS5", "SOCKS5 proxy with remote DNS resolution", 1080),
    SOCKS4("SOCKS4", "SOCKS4 basic TCP proxy", 1080),
    HTTP("HTTP", "Standard HTTP forward proxy", 8080),
    HTTPS("HTTPS", "Encrypted HTTPS proxy with TLS handshake", 443),
    HTTP_CONNECT("HTTP CONNECT", "HTTP CONNECT tunneling with custom headers", 8080)
}

enum class WireGuardType(val displayName: String, val description: String) {
    MANUAL("Manual", "Configure client key, peer public key, and endpoint"),
    IMPORT_CONF("Import .conf", "Paste or load full WireGuard configuration text")
}

enum class PayloadPreset(val displayName: String) {
    STANDARD_GET("Standard GET"),
    CONNECT("CONNECT"),
    WEBSOCKET_UPGRADE("WebSocket Upgrade"),
    HOST_HEADER("Host-header"),
    SPLIT_PAYLOAD("Split payload"),
    CUSTOM("Custom");

    companion object {
        fun getTemplate(preset: PayloadPreset): String {
            return when (preset) {
                STANDARD_GET -> "GET / HTTP/1.1[crlf]Host: [host][crlf]User-Agent: [ua][crlf]Connection: Upgrade[crlf][crlf]"
                CONNECT -> "CONNECT [host]:[port] HTTP/1.1[crlf]Host: [host][crlf]User-Agent: [ua][crlf]Proxy-Connection: Keep-Alive[crlf][crlf]"
                WEBSOCKET_UPGRADE -> "GET / HTTP/1.1[crlf]Host: [host][crlf]Upgrade: websocket[crlf]Connection: Upgrade[crlf]Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==[crlf]Sec-WebSocket-Version: 13[crlf]User-Agent: [ua][crlf][crlf]"
                HOST_HEADER -> "POST / HTTP/1.1[crlf]Host: [sni][crlf]X-Online-Host: [host][crlf]X-Forward-Host: [host][crlf]User-Agent: [ua][crlf]Connection: Keep-Alive[crlf][crlf]"
                SPLIT_PAYLOAD -> "GET http://[host]/ HTTP/1.1[crlf]Host: [sni][crlf]X-Forward-For: 127.0.0.1[crlf][split]Connection: Upgrade[crlf]User-Agent: [ua][crlf][crlf]"
                CUSTOM -> "GET / HTTP/1.1[crlf]Host: [host][crlf]User-Agent: [ua][crlf][crlf]"
            }
        }

        fun renderPreview(template: String, host: String, port: String, sni: String): String {
            val effHost = if (host.isNotBlank()) host else "example.com"
            val effPort = if (port.isNotBlank()) port else "443"
            val effSni = if (sni.isNotBlank()) sni else effHost
            val effUa = "Mozilla/5.0 (Linux; Android)"

            return template
                .replace("[host]", effHost)
                .replace("[port]", effPort)
                .replace("[sni]", effSni)
                .replace("[ua]", effUa)
                .replace("[split]", "\n--- [PACKET SPLIT] ---\n")
                .replace("[crlf]", "\n")
        }
    }
}

data class ServerEditorFormState(
    val editingId: String? = null,
    val level1Protocol: Level1Protocol = Level1Protocol.SSH,
    val sshType: SshType = SshType.SSH_SSL_STUNNEL,
    val proxyType: ProxyType = ProxyType.SOCKS5,
    val wireGuardType: WireGuardType = WireGuardType.MANUAL,
    val v2RayType: V2RayType = V2RayType.VMESS,
    val name: String = "Personal Server",
    val host: String = "",
    val port: String = "443",
    val countryCode: String = "US",
    val sshUser: String = "root",
    val authType: AuthType = AuthType.PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val sni: String = "",
    val payloadPreset: PayloadPreset = PayloadPreset.STANDARD_GET,
    val customPayload: String = PayloadPreset.getTemplate(PayloadPreset.STANDARD_GET),
    val proxyChainHost: String = "",
    val proxyChainPort: String = "8080",
    val proxyChainUser: String = "",
    val proxyChainPass: String = "",
    val proxyUser: String = "",
    val proxyPass: String = "",
    val wgPrivateKey: String = "",
    val wgPublicKey: String = "",
    val wgPeerEndpoint: String = "",
    val wgInterfaceAddress: String = "10.0.0.2/32",
    val wgInterfaceDns: String = "1.1.1.1",
    val wireGuardConfText: String = "",
    val v2rayUuid: String = "",
    val v2rayAlterId: String = "0",
    val v2raySecurity: String = "auto",
    val v2rayNetwork: String = "tcp",
    val v2rayWsPath: String = "",
    val v2rayHostHeader: String = "",
    val v2rayFingerprint: String = "",
    val v2rayPublicKey: String = "",
    val v2rayShortId: String = "",
    val v2rayFlow: String = "",
    val v2rayMethod: String = "aes-256-gcm",
    val v2rayTls: Boolean = true,
    val v2rayReality: Boolean = false,
    val isFavorite: Boolean = false
) : Serializable
