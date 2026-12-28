package com.rafiullah.rafinet.core.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.MainActivity
import com.rafiullah.rafinet.RafiNetApp
import com.rafiullah.rafinet.core.location.GeoIpHelper
import com.rafiullah.rafinet.core.location.MockLocationManager
import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.CrashHandler
import com.rafiullah.rafinet.core.model.ProtocolSelection
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.SplitTunnelMode
import com.rafiullah.rafinet.core.model.TrafficStats
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.model.TunnelSettings
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.core.model.VpnStatus
import com.rafiullah.rafinet.core.tunnel.HostKeyMismatchException
import com.rafiullah.rafinet.core.tunnel.SshTlsTunnelManager
import com.rafiullah.rafinet.core.tunnel.hev.HevSocks5Tunnel
import com.rafiullah.rafinet.core.tunnel.packet.Tun2SocksRouter
import com.rafiullah.rafinet.core.tunnel.proxy.HttpConnectBridge
import com.rafiullah.rafinet.core.tunnel.v2ray.V2RayTunnelManager
import com.rafiullah.rafinet.core.tunnel.wireguard.WireGuardTunnelManager
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

class RafiNetVpnService : VpnService() {

    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        AppLogger.e(TAG, "Uncaught exception in VpnService coroutineScope: ${throwable.message}", throwable)
        CrashHandler.saveCrashReport(applicationContext, Thread.currentThread(), throwable)
        CrashHandler.logLifecycleEvent(applicationContext, "EXCEPTION in VpnService: ${throwable.message}")
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + coroutineExceptionHandler)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var tunnelManager: SshTlsTunnelManager? = null
    private var wireguardManager: WireGuardTunnelManager? = null
    private var v2rayManager: V2RayTunnelManager? = null
    private var httpConnectBridge: HttpConnectBridge? = null
    private var mockLocationManager: MockLocationManager? = null
    private var packetRouter: Tun2SocksRouter? = null
    private var activeProfile: ServerProfile? = null
    private var currentSettings: TunnelSettings = TunnelSettings()
    private var connectJob: Job? = null
    private var rotatingIpJob: Job? = null
    private var mockLocationJob: Job? = null
    private var nativeStatsJob: Job? = null
    private var reconnectAttempt = 0

    private lateinit var connectivityManager: ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        mockLocationManager = MockLocationManager(applicationContext)
        wireguardManager = WireGuardTunnelManager(
            context = applicationContext,
            scope = serviceScope,
            onConnectionLost = { onTunnelDropped() },
            onTrafficStatsUpdate = { stats ->
                _vpnStatusFlow.value = _vpnStatusFlow.value.copy(stats = stats)
                updateNotificationStats(stats)
            }
        )
        httpConnectBridge = HttpConnectBridge(
            scope = serviceScope,
            protectSocket = { socket -> protect(socket) },
            localPort = 10809
        )
        v2rayManager = V2RayTunnelManager(
            context = applicationContext,
            protectSocket = { socket -> protect(socket) }
        )
        createNotificationChannel()
        registerNetworkCallback()
        CrashHandler.logLifecycleEvent(applicationContext, "RafiNetVpnService onCreate completed")
        AppLogger.i(TAG, "RafiNetVpnService initialized with WireGuard, V2Ray, Proxy, and SSH-TLS engines")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_CONNECT
        if (action == ACTION_RELOAD_SETTINGS && _vpnStatusFlow.value.state != VpnState.CONNECTED) {
            stopSelf()
            return START_NOT_STICKY
        }
        promoteToForegroundImmediate()
        CrashHandler.logLifecycleEvent(applicationContext, "onStartCommand action=$action")
        when (action) {
            ACTION_CONNECT -> {
                val profileId = intent?.getStringExtra(EXTRA_PROFILE_ID)
                startVpn(profileId)
            }
            ACTION_DISCONNECT -> {
                stopVpn(userInitiated = true)
            }
            ACTION_RECONNECT -> {
                reconnectTunnel()
            }
            ACTION_RELOAD_SETTINGS -> {
                reloadSettingsInternal()
            }
        }
        return START_STICKY
    }

    private fun promoteToForegroundImmediate() {
        try {
            val notification = buildNotification("Initializing RafiNet...")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed immediate startForeground: ${e.message}", e)
        }
    }

    private fun reloadSettingsInternal() {
        serviceScope.launch {
            val app = applicationContext as RafiNetApp
            val newSettings = app.settingsRepository.getSettings()
            currentSettings = newSettings
            AppLogger.i(TAG, "Reloading VPN configuration (DiscoverLAN: ${newSettings.discoverOnLan}, GPS: ${newSettings.overrideGpsLocation})")

            if (newSettings.overrideGpsLocation && _vpnStatusFlow.value.state == VpnState.CONNECTED) {
                syncMockLocationToExitNode(activeProfile)
            } else if (!newSettings.overrideGpsLocation) {
                mockLocationJob?.cancel()
                mockLocationJob = null
                mockLocationManager?.stopMocking()
            }

            if (vpnInterface != null && _vpnStatusFlow.value.state == VpnState.CONNECTED) {
                try {
                    val oldRouter = packetRouter
                    HevSocks5Tunnel.stopTunnel()
                    oldRouter?.close()
                    vpnInterface?.close()
                    vpnInterface = null
                    establishTunInterface(newSettings)
                    AppLogger.i(TAG, "TUN interface refreshed with new settings")
                } catch (e: Exception) {
                    AppLogger.e(TAG, "Failed refreshing TUN interface: ${e.message}")
                }
            }
        }
    }

    private fun startVpn(profileId: String?) {
        connectJob?.cancel()
        connectJob = serviceScope.launch {
            val app = applicationContext as RafiNetApp
            val allProfiles = app.profileRepository.getAllProfiles()
            val settings = app.settingsRepository.getSettings()
            currentSettings = settings

            var profile = if (profileId != null) {
                app.profileRepository.getProfileById(profileId)
            } else {
                allProfiles.firstOrNull()
            }

            if (profile != null && settings.protocolSelection != ProtocolSelection.AUTO) {
                val matched = allProfiles.firstOrNull {
                    when (settings.protocolSelection) {
                        ProtocolSelection.SSH_TLS -> it.protocol == TunnelProtocol.SSH_TLS
                        ProtocolSelection.WIREGUARD -> it.protocol == TunnelProtocol.WIREGUARD
                        ProtocolSelection.PROXY -> it.protocol == TunnelProtocol.SOCKS5 || it.protocol == TunnelProtocol.HTTP_PROXY
                        ProtocolSelection.V2RAY -> it.protocol == TunnelProtocol.V2RAY
                        ProtocolSelection.AUTO -> true
                    }
                }
                if (matched != null) profile = matched
            }

            if (profile == null) {
                updateStatus(VpnStatus(state = VpnState.FAILED, errorMessage = "No server profile available"))
                stopSelf()
                return@launch
            }

            activeProfile = profile
            updateStatus(VpnStatus(state = VpnState.CONNECTING, activeProfile = profile))
            promoteToForegroundWithNotification("Connecting to ${profile.name}…")

            try {
                when (profile.protocol) {
                    TunnelProtocol.WIREGUARD -> {
                        wireguardManager?.connect(profile, settings)
                    }
                    TunnelProtocol.V2RAY -> {
                        val socksPort = v2rayManager?.connect(profile, settings) ?: settings.socksPort
                        establishTunInterface(settings, targetSocksPort = socksPort)
                    }
                    TunnelProtocol.HTTP_PROXY, TunnelProtocol.HTTPS_PROXY, TunnelProtocol.HTTP_CONNECT -> {
                        httpConnectBridge?.start(profile)
                        establishTunInterface(settings, targetSocksPort = 10809)
                    }
                    TunnelProtocol.SOCKS5, TunnelProtocol.SOCKS4 -> {
                        establishTunInterface(settings, targetSocksPort = profile.port)
                    }
                    TunnelProtocol.SSH_TLS, TunnelProtocol.SSH_SOCKS -> {
                        // CRITICAL: Connect SSH/TLS & bind LocalSocks5Bridge BEFORE establishing TUN!
                        // Otherwise DNS/TCP handshake packets are captured by the dead TUN interface.
                        connectTunnelWithRetry(profile, settings)
                        establishTunInterface(settings, targetSocksPort = settings.socksPort)
                    }
                }

                onConnectedSuccessfully(profile, settings)

            } catch (e: HostKeyMismatchException) {
                handleHostKeyMismatch(e)
            } catch (e: Exception) {
                AppLogger.e(TAG, "Connection failed: ${e.message}", e)
                handleConnectionFailure(e.message ?: "Failed connecting to server")
            }
        }
    }

    private fun promoteToForegroundWithNotification(text: String) {
        try {
            val notification = buildNotification(text)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {}
    }

    private fun onConnectedSuccessfully(profile: ServerProfile, settings: TunnelSettings) {
        val app = applicationContext as RafiNetApp
        activeProfile = profile
        reconnectAttempt = 0
        val connectedTime = System.currentTimeMillis()
        val connectedElapsed = android.os.SystemClock.elapsedRealtime()
        serviceScope.launch { app.profileRepository.updateLastConnected(profile.id) }

        updateStatus(
            VpnStatus(
                state = VpnState.CONNECTED,
                activeProfile = profile,
                connectedSince = connectedTime,
                connectedAtElapsedRealtime = connectedElapsed
            )
        )
        promoteToForegroundWithNotification("Protected: ${profile.name} (${profile.protocol.name})")
        AppLogger.i(TAG, "RafiNet VPN tunnel active via ${profile.protocol.name} on ${profile.name}")

        if (settings.overrideGpsLocation) {
            // Start promptly with country centroid while user is still in-app so FGS promotion succeeds,
            // then refine immediately with live exit-node Geo-IP coordinates.
            if (mockLocationManager?.status?.value?.isActive != true) {
                val initialCountryGeo = GeoIpHelper.fallbackLocationForCountryCode(profile.countryCode)
                if (initialCountryGeo != null) {
                    mockLocationManager?.startMocking(
                        initialCountryGeo.latitude,
                        initialCountryGeo.longitude,
                        initialCountryGeo.city,
                        initialCountryGeo.country,
                        null
                    )
                }
            }
            syncMockLocationToExitNode(profile)
        }

        if (settings.useRotatingIp) {
            startRotatingIpTimer(settings.rotatingIpIntervalMinutes)
        }
    }

    private fun syncMockLocationToExitNode(profile: ServerProfile?) {
        mockLocationJob?.cancel()
        mockLocationJob = serviceScope.launch {
            delay(350L)
            var geo = GeoIpHelper.lookupExitNodeLocation(forceRefresh = true)
            if (geo == null) {
                delay(750L)
                geo = GeoIpHelper.lookupExitNodeLocation(forceRefresh = true)
            }
            if (geo == null && profile != null) {
                val endpoint = profile.wgPeerEndpoint?.takeIf { it.isNotBlank() } ?: profile.host
                geo = GeoIpHelper.lookupIpOrHostLocation(endpoint)
            }
            if (geo == null && profile != null) {
                geo = GeoIpHelper.fallbackLocationForCountryCode(profile.countryCode)
            }
            if (geo != null && _vpnStatusFlow.value.state == VpnState.CONNECTED) {
                val app = applicationContext as RafiNetApp
                if (app.settingsRepository.getSettings().overrideGpsLocation) {
                    AppLogger.i(TAG, "Exit node geo-located at: ${geo.city}, ${geo.country} (${geo.ip}) -> ${geo.latitude}, ${geo.longitude}")
                    app.settingsRepository.setMockCoordinates(geo.latitude, geo.longitude)
                    mockLocationManager?.startMocking(
                        geo.latitude,
                        geo.longitude,
                        geo.city,
                        geo.country,
                        geo.ip
                    )
                }
            } else if (geo == null) {
                AppLogger.w(TAG, "Unable to resolve exit-node Geo-IP for mock location")
                com.rafiullah.rafinet.core.location.MockLocationService.reportError(
                    "Could not resolve VPN exit IP location; tap Sync to retry"
                )
            }
        }
    }

    private fun startRotatingIpTimer(intervalMinutes: Int) {
        rotatingIpJob?.cancel()
        rotatingIpJob = serviceScope.launch {
            val app = applicationContext as RafiNetApp
            val delayMs = intervalMinutes * 60 * 1000L
            while (isActive) {
                delay(delayMs)
                try {
                    val all = app.profileRepository.getAllProfiles()
                    if (all.size > 1) {
                        val currentId = activeProfile?.id
                        val currentIndex = all.indexOfFirst { it.id == currentId }
                        val nextIndex = if (currentIndex != -1) (currentIndex + 1) % all.size else 0
                        val next = all[nextIndex]
                        AppLogger.i(TAG, "Rotating IP: Seamlessly switching to ${next.name} (${next.host})")
                        startVpn(next.id)
                        break
                    }
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Rotating IP failed: ${e.message}")
                }
            }
        }
    }

    private fun establishTunInterface(settings: TunnelSettings, targetSocksPort: Int = settings.socksPort) {
        if (vpnInterface != null) return

        val mtu = if (settings.useSmallPackets) 1280 else settings.mtu
        AppLogger.i(TAG, "Establishing TUN interface (MTU: $mtu, DiscoverLAN: ${settings.discoverOnLan})…")
        val builder = Builder()
            .setSession("RafiNet")
            .setMtu(mtu)
            .addAddress("10.0.0.2", 30)

        if (settings.discoverOnLan) {
            val publicCidrs = listOf(
                Pair("1.0.0.0", 8), Pair("2.0.0.0", 7), Pair("4.0.0.0", 6), Pair("8.0.0.0", 7),
                Pair("11.0.0.0", 8), Pair("12.0.0.0", 6), Pair("16.0.0.0", 4), Pair("32.0.0.0", 3),
                Pair("64.0.0.0", 2), Pair("128.0.0.0", 3), Pair("160.0.0.0", 5), Pair("168.0.0.0", 6),
                Pair("172.0.0.0", 12), Pair("172.32.0.0", 11), Pair("172.64.0.0", 10), Pair("172.128.0.0", 9),
                Pair("173.0.0.0", 8), Pair("174.0.0.0", 7), Pair("176.0.0.0", 4), Pair("192.0.0.0", 9),
                Pair("192.128.0.0", 11), Pair("192.160.0.0", 13), Pair("192.169.0.0", 16), Pair("192.170.0.0", 15),
                Pair("192.172.0.0", 14), Pair("192.176.0.0", 12), Pair("192.192.0.0", 10), Pair("193.0.0.0", 8),
                Pair("194.0.0.0", 7), Pair("196.0.0.0", 6), Pair("200.0.0.0", 5), Pair("208.0.0.0", 4)
            )
            for ((ip, prefix) in publicCidrs) {
                try { builder.addRoute(ip, prefix) } catch (_: Exception) {}
            }
        } else {
            builder.addRoute("0.0.0.0", 0)
        }

        if (settings.ipv6RouteEnabled) {
            try {
                builder.addAddress("fc00::2", 126)
                builder.addRoute("::", 0)
            } catch (e: Exception) {
                AppLogger.w(TAG, "IPv6 route not supported: ${e.message}")
            }
        }

        val useNativeHev = HevSocks5Tunnel.isNativeAvailable()
        if (useNativeHev) {
            // Route DNS queries to hev-socks5-tunnel's local mapdns resolver so hostnames
            // are forwarded directly over TCP SOCKS5 (ATYP=0x03) without needing UDP.
            builder.addDnsServer(HevSocks5Tunnel.MAP_DNS_ADDRESS)
        } else {
            builder.addDnsServer(settings.dnsServer)
            if (settings.secondaryDnsServer.isNotBlank()) {
                builder.addDnsServer(settings.secondaryDnsServer)
            }
        }

        when (settings.splitTunnelMode) {
            SplitTunnelMode.EXCLUDE -> {
                for (pkg in settings.splitTunnelPackages) {
                    try { builder.addDisallowedApplication(pkg) } catch (_: Exception) {}
                }
            }
            SplitTunnelMode.INCLUDE -> {
                for (pkg in settings.splitTunnelPackages) {
                    try { builder.addAllowedApplication(pkg) } catch (_: Exception) {}
                }
            }
            SplitTunnelMode.ALL -> {}
        }

        builder.setBlocking(false)
        val pfd = builder.establish() ?: throw IllegalStateException("VpnService.Builder.establish() returned null")
        vpnInterface = pfd
        AppLogger.i(TAG, "TUN interface established (fd: ${pfd.fd}, nativeTun2Socks=$useNativeHev)")

        val configFile = HevSocks5Tunnel.createConfigFile(
            context = applicationContext,
            socksPort = targetSocksPort,
            mtu = mtu,
            enableMapDns = useNativeHev,
            includeIpv6 = settings.ipv6RouteEnabled
        )
        val startedNative = HevSocks5Tunnel.startTunnel(configFile, pfd.fd)

        if (startedNative) {
            startNativeStatsMonitor()
        } else {
            AppLogger.e(TAG, "CRITICAL: Native tun2socks (libhev-socks5-tunnel.so) is unavailable; TCP/UDP internet traffic cannot be routed")
            packetRouter = Tun2SocksRouter(
                pfd = pfd,
                socksPort = targetSocksPort,
                isTunnelReady = {
                    tunnelManager?.isTunnelActive() == true ||
                        wireguardManager?.isTunnelActive() == true ||
                        v2rayManager?.isTunnelActive() == true
                },
                onTrafficStatsUpdate = { stats ->
                    _vpnStatusFlow.value = _vpnStatusFlow.value.copy(stats = stats)
                    updateNotificationStats(stats)
                }
            )
            packetRouter?.start()
        }
    }

    private fun startNativeStatsMonitor() {
        nativeStatsJob?.cancel()
        nativeStatsJob = serviceScope.launch {
            val startMs = System.currentTimeMillis()
            var lastTxBytes = 0L
            var lastRxBytes = 0L
            while (isActive && HevSocks5Tunnel.isTunnelRunning()) {
                delay(1000L)
                val raw = HevSocks5Tunnel.getStats()
                val txBytes = if (raw != null && raw.size >= 4) raw[1] else lastTxBytes
                val rxBytes = if (raw != null && raw.size >= 4) raw[3] else lastRxBytes
                val upBps = ((txBytes - lastTxBytes).coerceAtLeast(0L)) * 8L
                val downBps = ((rxBytes - lastRxBytes).coerceAtLeast(0L)) * 8L
                lastTxBytes = txBytes
                lastRxBytes = rxBytes
                val stats = TrafficStats(
                    uploadSpeedBps = upBps,
                    downloadSpeedBps = downBps,
                    totalBytesUploaded = txBytes,
                    totalBytesDownloaded = rxBytes,
                    sessionDurationSeconds = (System.currentTimeMillis() - startMs) / 1000L
                )
                _vpnStatusFlow.value = _vpnStatusFlow.value.copy(stats = stats)
                updateNotificationStats(stats)
            }
        }
    }

    private suspend fun connectTunnelWithRetry(initialProfile: ServerProfile, settings: TunnelSettings) {
        var currentProfile = initialProfile
        reconnectAttempt = 0
        var consecutiveFailures = 0
        val app = applicationContext as RafiNetApp

        while (serviceScope.isActive) {
            try {
                tunnelManager?.close()
                val manager = SshTlsTunnelManager(
                    scope = serviceScope,
                    protectSocket = { socket -> protect(socket) },
                    onConnectionLost = { onTunnelDropped() },
                    onHostKeyTofu = { prof, fingerprint ->
                        activeProfile = prof.copy(sshHostKeyFingerprint = fingerprint)
                        serviceScope.launch {
                            app.profileRepository.updateHostKeyFingerprint(prof.id, fingerprint)
                            AppLogger.i(TAG, "Saved encrypted TOFU host key fingerprint for ${prof.name}")
                        }
                    }
                )
                tunnelManager = manager
                manager.connect(currentProfile, settings)
                break

            } catch (e: HostKeyMismatchException) {
                throw e
            } catch (e: Exception) {
                consecutiveFailures++
                reconnectAttempt++
                AppLogger.w(TAG, "Attempt $reconnectAttempt for ${currentProfile.name} failed: ${e.message}")

                if (!settings.autoReconnect) throw e

                if (settings.autoFailover && consecutiveFailures >= 3) {
                    try {
                        val all = app.profileRepository.getAllProfiles()
                        if (all.size > 1) {
                            val currentIndex = all.indexOfFirst { it.id == currentProfile.id }
                            val nextIndex = if (currentIndex != -1) (currentIndex + 1) % all.size else 0
                            val nextProfile = all[nextIndex]
                            if (nextProfile.id != currentProfile.id) {
                                AppLogger.w(TAG, "Auto-failover switching from ${currentProfile.name} to ${nextProfile.name}")
                                currentProfile = nextProfile
                                activeProfile = nextProfile
                                consecutiveFailures = 0
                                updateStatus(VpnStatus(state = VpnState.RECONNECTING, activeProfile = currentProfile, killSwitchTriggered = true))
                                promoteToForegroundWithNotification("Failover: Connecting to ${currentProfile.name}…")
                                delay(1000)
                                continue
                            }
                        }
                    } catch (_: Exception) {}
                }

                val delayTimeMs = calculateBackoffWithJitter(reconnectAttempt)
                updateStatus(VpnStatus(state = VpnState.RECONNECTING, activeProfile = currentProfile, killSwitchTriggered = true))
                promoteToForegroundWithNotification("Reconnecting (${reconnectAttempt})…")
                delay(delayTimeMs)
            }
        }
    }

    private fun onTunnelDropped() {
        AppLogger.w(TAG, "Tunnel dropped! Kill Switch blackholing traffic")
        updateStatus(_vpnStatusFlow.value.copy(state = VpnState.KILL_SWITCH_ACTIVE, killSwitchTriggered = true))
        promoteToForegroundWithNotification("Kill Switch Active: Traffic dropped")
        if (currentSettings.autoReconnect) reconnectTunnel()
    }

    private fun reconnectTunnel() {
        val currentStatus = _vpnStatusFlow.value
        if (currentStatus.errorMessage?.startsWith("HOST_KEY_MISMATCH|") == true) {
            AppLogger.w(TAG, "Reconnect skipped: waiting for user decision on host key change")
            return
        }
        val baseProfile = activeProfile ?: return
        connectJob?.cancel()
        connectJob = serviceScope.launch {
            val app = applicationContext as RafiNetApp
            val profile = app.profileRepository.getProfileById(baseProfile.id) ?: baseProfile
            activeProfile = profile
            try {
                when (profile.protocol) {
                    TunnelProtocol.WIREGUARD -> wireguardManager?.connect(profile, currentSettings)
                    TunnelProtocol.V2RAY -> {
                        val socksPort = v2rayManager?.connect(profile, currentSettings) ?: currentSettings.socksPort
                        establishTunInterface(currentSettings, socksPort)
                    }
                    TunnelProtocol.HTTP_PROXY, TunnelProtocol.HTTPS_PROXY, TunnelProtocol.HTTP_CONNECT -> {
                        httpConnectBridge?.start(profile)
                        establishTunInterface(currentSettings, 10809)
                    }
                    TunnelProtocol.SOCKS5, TunnelProtocol.SOCKS4 -> establishTunInterface(currentSettings, profile.port)
                    TunnelProtocol.SSH_TLS, TunnelProtocol.SSH_SOCKS -> {
                        connectTunnelWithRetry(profile, currentSettings)
                        establishTunInterface(currentSettings, currentSettings.socksPort)
                    }
                }
                onConnectedSuccessfully(profile, currentSettings)
            } catch (e: HostKeyMismatchException) {
                handleHostKeyMismatch(e)
            } catch (e: Exception) {
                handleConnectionFailure(e.message ?: "Reconnect failed")
            }
        }
    }

    private fun handleHostKeyMismatch(e: HostKeyMismatchException) {
        AppLogger.e(TAG, "BLOCKED: SSH host key changed on ${e.serverName}: ${e.message}")
        updateStatus(
            VpnStatus(
                state = VpnState.KILL_SWITCH_ACTIVE,
                activeProfile = e.profile,
                errorMessage = "HOST_KEY_MISMATCH|${e.expectedFingerprint}|${e.actualFingerprint}",
                killSwitchTriggered = true
            )
        )
        promoteToForegroundWithNotification("Security Warning: Server key changed! Traffic blocked.")
    }

    private fun handleConnectionFailure(message: String) {
        val profile = activeProfile
        if (currentSettings.killSwitchEnabled) {
            updateStatus(VpnStatus(state = VpnState.KILL_SWITCH_ACTIVE, activeProfile = profile, errorMessage = message, killSwitchTriggered = true))
            promoteToForegroundWithNotification("Kill Switch: Connection lost")
        } else {
            stopVpn(userInitiated = false, error = message)
        }
    }

    private fun stopVpn(userInitiated: Boolean, error: String? = null) {
        AppLogger.i(TAG, "Stopping VPN (userInitiated: $userInitiated)")
        connectJob?.cancel()
        connectJob = null
        rotatingIpJob?.cancel()
        rotatingIpJob = null
        mockLocationJob?.cancel()
        mockLocationJob = null
        nativeStatsJob?.cancel()
        nativeStatsJob = null

        mockLocationManager?.stopMocking()
        httpConnectBridge?.stop()
        v2rayManager?.close()
        wireguardManager?.disconnect()

        tunnelManager?.close()
        tunnelManager = null

        HevSocks5Tunnel.stopTunnel()
        packetRouter?.close()
        packetRouter = null

        try { vpnInterface?.close() } catch (_: Exception) {}
        vpnInterface = null

        val finalState = if (error != null) VpnState.FAILED else VpnState.DISCONNECTED
        updateStatus(VpnStatus(state = finalState, activeProfile = activeProfile, errorMessage = error))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        AppLogger.w(TAG, "VpnService onRevoke()")
        stopVpn(userInitiated = true)
        super.onRevoke()
    }

    private fun registerNetworkCallback() {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val status = _vpnStatusFlow.value
                val isHostKeyBlocked = status.errorMessage?.startsWith("HOST_KEY_MISMATCH|") == true
                if (!isHostKeyBlocked &&
                    (status.state == VpnState.KILL_SWITCH_ACTIVE || status.state == VpnState.RECONNECTING)
                ) {
                    reconnectTunnel()
                }
            }
            override fun onLost(network: Network) {
                AppLogger.w(TAG, "Network lost: $network")
            }
        }
        try { connectivityManager.registerNetworkCallback(request, networkCallback!!) } catch (_: Exception) {}
    }

    private fun updateStatus(status: VpnStatus) {
        _vpnStatusFlow.value = status
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RafiNetVpnService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("RafiNet VPN")
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_stat_rafinet)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Disconnect", disconnectIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun updateNotificationStats(stats: TrafficStats) {
        val upFormatted = formatBytes(stats.uploadSpeedBps) + "/s"
        val downFormatted = formatBytes(stats.downloadSpeedBps) + "/s"
        val text = "▲ $upFormatted  ▼ $downFormatted | Protected"
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1_048_576 -> String.format("%.1f MB", bytes / 1_048_576.0)
            bytes >= 1_024 -> String.format("%.1f KB", bytes / 1_024.0)
            else -> "$bytes B"
        }
    }

    override fun onDestroy() {
        stopVpn(userInitiated = true)
        networkCallback?.let {
            try { connectivityManager.unregisterNetworkCallback(it) } catch (_: Exception) {}
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val TAG = "RafiNetVpn"
        const val CHANNEL_ID = "rafinet_channel"
        const val NOTIFICATION_ID = 4040

        const val ACTION_CONNECT = "com.rafiullah.rafinet.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.rafiullah.rafinet.ACTION_DISCONNECT"
        const val ACTION_RECONNECT = "com.rafiullah.rafinet.ACTION_RECONNECT"
        const val ACTION_RELOAD_SETTINGS = "com.rafiullah.rafinet.ACTION_RELOAD_SETTINGS"
        const val EXTRA_PROFILE_ID = "extra_profile_id"

        private val _vpnStatusFlow = MutableStateFlow(VpnStatus())
        val vpnStatusFlow: StateFlow<VpnStatus> = _vpnStatusFlow.asStateFlow()

        fun start(context: Context, profileId: String? = null) {
            val intent = Intent(context, RafiNetVpnService::class.java).apply {
                action = ACTION_CONNECT
                profileId?.let { putExtra(EXTRA_PROFILE_ID, it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RafiNetVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            context.startService(intent)
        }

        fun reconnect(context: Context) {
            val intent = Intent(context, RafiNetVpnService::class.java).apply {
                action = ACTION_RECONNECT
            }
            context.startService(intent)
        }

        fun reloadSettings(context: Context) {
            if (_vpnStatusFlow.value.state != VpnState.CONNECTED) return
            val intent = Intent(context, RafiNetVpnService::class.java).apply {
                action = ACTION_RELOAD_SETTINGS
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {}
        }

        fun calculateBackoffWithJitter(attempt: Int): Long {
            val exponent = (attempt - 1).coerceAtLeast(0).coerceAtMost(5)
            val baseDelay = (1L shl exponent) * 1000L
            val jitter = Random.nextLong(0, 1500)
            return (baseDelay + jitter).coerceAtMost(30000L)
        }
    }
}
