package com.rafiullah.rafinet.core.model

import java.io.Serializable

enum class AuthType {
    PASSWORD,
    PRIVATE_KEY
}

enum class TunnelProtocol {
    SSH_TLS,
    WIREGUARD,
    SOCKS5,
    SOCKS4,
    HTTP_PROXY,
    HTTPS_PROXY,
    HTTP_CONNECT,
    SSH_SOCKS,
    V2RAY
}

enum class ProtocolSelection {
    AUTO,
    SSH_TLS,
    WIREGUARD,
    PROXY,
    V2RAY
}

enum class VpnState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    KILL_SWITCH_ACTIVE,
    FAILED
}

data class TrafficStats(
    val uploadSpeedBps: Long = 0L,
    val downloadSpeedBps: Long = 0L,
    val totalBytesUploaded: Long = 0L,
    val totalBytesDownloaded: Long = 0L,
    val sessionDurationSeconds: Long = 0L
) : Serializable

data class VpnStatus(
    val state: VpnState = VpnState.DISCONNECTED,
    val activeProfile: ServerProfile? = null,
    val connectedSince: Long = 0L,
    val connectedAtElapsedRealtime: Long = 0L,
    val stats: TrafficStats = TrafficStats(),
    val errorMessage: String? = null,
    val killSwitchTriggered: Boolean = false
) : Serializable

data class ServerProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 443,
    val sshUser: String = "root",
    val authType: AuthType = AuthType.PASSWORD,
    val password: String? = null,
    val privateKey: String? = null,
    val privateKeyPassphrase: String? = null,
    val tlsEnabled: Boolean = true,
    val sni: String = "",
    val alpn: String = "",
    val customPayload: String? = null,
    val countryCode: String = "US",
    val protocol: TunnelProtocol = TunnelProtocol.SSH_TLS,
    val proxyType: String = "SOCKS5",
    val proxyUsername: String? = null,
    val proxyPassword: String? = null,
    val proxyTlsEnabled: Boolean = false,
    val proxySupportsUdp: Boolean = true,
    val wgPrivateKey: String? = null,
    val wgPublicKey: String? = null,
    val wgPresharedKey: String? = null,
    val wgInterfaceAddress: String? = "10.0.0.2/32",
    val wgInterfaceDns: String? = "1.1.1.1",
    val wgInterfaceMtu: Int = 1420,
    val wgPeerEndpoint: String? = null,
    val wgPeerAllowedIps: String? = "0.0.0.0/0, ::/0",
    val wgPeerPersistentKeepalive: Int = 25,
    val isFavorite: Boolean = false,
    val customIconPath: String? = null,
    val lastConnectedTimestamp: Long = 0L,
    val lastLatencyMs: Long = -1L,
    val sshHostKeyFingerprint: String? = null,
    val isOfficial: Boolean = false,
    val v2rayType: String = "VMESS",
    val v2rayUuid: String? = null,
    val v2rayAlterId: Int = 0,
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
    val v2rayReality: Boolean = false
) : Serializable



data class SpeedTestResult(
    val id: String,
    val timestamp: Long,
    val pingMs: Long,
    val jitterMs: Long,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val serverLocation: String
)
