package com.rafiullah.rafinet.core.tunnel.wireguard

import android.content.Context
import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TrafficStats
import com.rafiullah.rafinet.core.model.TunnelSettings
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class WireGuardTunnelManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onConnectionLost: () -> Unit,
    private val onTrafficStatsUpdate: (TrafficStats) -> Unit
) {
    private var backend: Backend? = null
    private var activeTunnel: Tunnel? = null
    private var statsJob: Job? = null
    private var isConnected = false

    private val TAG = "WireGuardTunnel"

    init {
        val appContext = context.applicationContext
        try {
            // Proactively set the static socketDirectory field on GoBackend class before any instance is created.
            // This is the strongest way to prevent the mkdir permission error in native Go code.
            val socketDir = java.io.File(appContext.cacheDir, "wireguard")
            if (!socketDir.exists()) socketDir.mkdirs()

            try {
                val field = GoBackend::class.java.getDeclaredField("socketDirectory")
                field.isAccessible = true
                field.set(null, socketDir)
                AppLogger.i(TAG, "WireGuard static socketDirectory set to: ${socketDir.absolutePath}")
            } catch (e: Exception) {
                AppLogger.w(TAG, "Failed setting static socketDirectory: ${e.message}")
            }

            val goBackend = GoBackend(appContext)
            
            // Also set on the instance just in case
            try {
                val field = goBackend.javaClass.getDeclaredField("socketDirectory")
                field.isAccessible = true
                field.set(goBackend, socketDir)
            } catch (_: Exception) {}
            
            backend = goBackend
            AppLogger.i(TAG, "WireGuard GoBackend initialized with context: ${appContext.packageName}")
        } catch (t: Throwable) {
            AppLogger.w(TAG, "WireGuard GoBackend native library unavailable: ${t.message}")
        }
    }

    suspend fun connect(profile: ServerProfile, settings: TunnelSettings) {
        val currentBackend = backend ?: throw IllegalStateException("WireGuard native backend is not supported on this device architecture")

        try {
            val config = WireGuardConfigHelper.toWireGuardConfig(profile)
            val tunnelName = "wg_${profile.id.take(8)}"
            val tunnel = object : Tunnel {
                override fun getName(): String = tunnelName
                override fun onStateChange(newState: Tunnel.State) {
                    AppLogger.d(TAG, "WireGuard tunnel state changed: $newState")
                    if (newState == Tunnel.State.DOWN && isConnected) {
                        isConnected = false
                        onConnectionLost()
                    }
                }
            }

            activeTunnel = tunnel
            AppLogger.i(TAG, "Starting WireGuard tunnel to ${profile.wgPeerEndpoint ?: profile.host}...")
            currentBackend.setState(tunnel, Tunnel.State.UP, config)
            isConnected = true
            AppLogger.i(TAG, "WireGuard tunnel established (State: UP)")

            startStatsPolling(tunnel)
        } catch (e: Exception) {
            isConnected = false
            AppLogger.e(TAG, "WireGuard connection failed: ${e.message}", e)
            throw e
        }
    }

    private fun startStatsPolling(tunnel: Tunnel) {
        statsJob?.cancel()
        statsJob = scope.launch {
            var lastRx = 0L
            var lastTx = 0L
            var lastTime = System.currentTimeMillis()

            while (isActive && isConnected) {
                delay(1000)
                try {
                    val stats = backend?.getStatistics(tunnel)
                    if (stats != null) {
                        val currentRx = stats.totalRx()
                        val currentTx = stats.totalTx()
                        val now = System.currentTimeMillis()
                        val elapsedSec = ((now - lastTime) / 1000L).coerceAtLeast(1L)

                        val downSpeed = if (lastRx > 0) ((currentRx - lastRx) / elapsedSec).coerceAtLeast(0) else 0L
                        val upSpeed = if (lastTx > 0) ((currentTx - lastTx) / elapsedSec).coerceAtLeast(0) else 0L

                        lastRx = currentRx
                        lastTx = currentTx
                        lastTime = now

                        onTrafficStatsUpdate(
                            TrafficStats(
                                uploadSpeedBps = upSpeed,
                                downloadSpeedBps = downSpeed,
                                totalBytesUploaded = currentTx,
                                totalBytesDownloaded = currentRx
                            )
                        )
                    }
                } catch (_: Exception) {}
            }
        }
    }

    fun isTunnelActive(): Boolean = isConnected

    fun disconnect() {
        isConnected = false
        statsJob?.cancel()
        statsJob = null
        val tunnel = activeTunnel
        if (tunnel != null && backend != null) {
            try {
                backend?.setState(tunnel, Tunnel.State.DOWN, null)
                AppLogger.i(TAG, "WireGuard tunnel closed")
            } catch (e: Exception) {
                AppLogger.w(TAG, "Error stopping WireGuard: ${e.message}")
            }
        }
        activeTunnel = null
    }
}
