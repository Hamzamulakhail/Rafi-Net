package com.rafiullah.rafinet.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.rafiullah.rafinet.core.model.AuthType
import com.rafiullah.rafinet.core.model.TunnelProtocol

@Entity(tableName = "server_profiles")
data class ServerProfileEntity(
    @PrimaryKey val id: String,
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
    val alpn: String = "http/1.1",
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
)

@Entity(tableName = "speed_test_results")
data class SpeedTestResultEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val pingMs: Long,
    val jitterMs: Long,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val serverLocation: String
)
