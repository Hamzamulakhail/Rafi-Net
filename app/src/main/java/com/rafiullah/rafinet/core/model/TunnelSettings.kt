package com.rafiullah.rafinet.core.model

import java.io.Serializable

enum class SplitTunnelMode {
    ALL,
    EXCLUDE,
    INCLUDE
}

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

data class TunnelSettings(
    val killSwitchEnabled: Boolean = true,
    val autoReconnect: Boolean = true,
    val autoConnectOnBoot: Boolean = false,
    val autoConnectUntrustedWifi: Boolean = false,
    val autoFailover: Boolean = false, // Default OFF
    val remoteDnsOverSocks: Boolean = true,
    val dnsServer: String = "1.1.1.1",
    val secondaryDnsServer: String = "8.8.8.8",
    val ipv6RouteEnabled: Boolean = true,
    val mtu: Int = 1420,
    val useSmallPackets: Boolean = false,
    val socksPort: Int = 10808,
    val sshKeepAliveIntervalSeconds: Int = 15,
    val splitTunnelMode: SplitTunnelMode = SplitTunnelMode.ALL,
    val splitTunnelPackages: Set<String> = emptySet(),
    val biometricLockEnabled: Boolean = false,
    val preventScreenshots: Boolean = false,
    val discoverOnLan: Boolean = true,
    val overrideGpsLocation: Boolean = false, // Default OFF
    val mockLatitude: Double? = null,
    val mockLongitude: Double? = null,
    val dnsProvider: String = "Cloudflare",
    val useRotatingIp: Boolean = false, // Default OFF
    val rotatingIpIntervalMinutes: Int = 10,
    val protocolSelection: ProtocolSelection = ProtocolSelection.AUTO,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val languageCode: String = "en",
    val isOnboardingCompleted: Boolean = false,
    val notificationPermissionAsked: Boolean = false,
    val notificationPermissionDenied: Boolean = false,
    val lockdownReminderDismissed: Boolean = false,
    val locationPermissionDenied: Boolean = false,
    val githubRepo: String = "",
    val githubBranch: String = "main",
    val lastRemoteSyncMs: Long = 0L,
    val remoteAnnouncement: String = "",
    val remoteMinVersionCode: Int = 0
) : Serializable
