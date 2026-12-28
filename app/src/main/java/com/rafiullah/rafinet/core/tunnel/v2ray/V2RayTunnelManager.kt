package com.rafiullah.rafinet.core.tunnel.v2ray

import android.content.Context
import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.TunnelSettings
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages V2Ray / Xray connections (VMess, VLESS, Trojan, Shadowsocks).
 * - If `libv2ray.aar` (`libv2ray.Libv2ray`) is bundled in the APK, starts the full Xray/V2Ray core.
 * - For Trojan-over-TLS over TCP, falls back to the real pure-Kotlin [TrojanBridge].
 * - For VMess / VLESS / Shadowsocks without `libv2ray.aar`, fails honestly with a clear message.
 */
class V2RayTunnelManager(
    private val context: Context,
    private val protectSocket: (Socket) -> Boolean
) : Closeable {

    private val isActive = AtomicBoolean(false)
    private var trojanBridge: TrojanBridge? = null
    private var v2rayPointInstance: Any? = null

    fun isTunnelActive(): Boolean = isActive.get()

    fun isCoreLibraryBundled(): Boolean {
        return try {
            Class.forName("libv2ray.Libv2ray")
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun connect(profile: ServerProfile, settings: TunnelSettings): Int {
        close()
        val type = profile.v2rayType.uppercase()
        val configJson = V2RayConfigGenerator.generateClientConfig(
            profile = profile,
            socksPort = settings.socksPort,
            dnsServer = settings.dnsServer
        )
        AppLogger.i(TAG, "Starting V2Ray ($type) to ${profile.host}:${profile.port} (network=${profile.v2rayNetwork})")

        // 1. Prefer full native libv2ray core when present
        if (isCoreLibraryBundled()) {
            try {
                val started = startNativeLibv2ray(configJson)
                if (started) {
                    isActive.set(true)
                    AppLogger.i(TAG, "libv2ray core started on 127.0.0.1:${settings.socksPort}")
                    return settings.socksPort
                }
            } catch (t: Throwable) {
                AppLogger.e(TAG, "libv2ray core failed to start: ${t.message}", t)
                throw IllegalStateException("V2Ray core failed: ${t.message}", t)
            }
        }

        // 2. Real pure-Kotlin Trojan-over-TLS fallback for TCP+TLS Trojan servers
        if (type == "TROJAN" && profile.v2rayNetwork.equals("tcp", ignoreCase = true) && profile.v2rayTls) {
            // Verify TCP reachability before declaring tunnel active
            val probe = Socket()
            try {
                protectSocket(probe)
                probe.connect(InetSocketAddress(profile.host, profile.port), 10_000)
            } finally {
                runCatching { probe.close() }
            }

            val bridge = TrojanBridge(localPort = settings.socksPort, protectSocket = protectSocket)
            if (!bridge.start(profile)) {
                bridge.close()
                throw IllegalStateException("Failed to start Trojan-TLS local bridge on port ${settings.socksPort}")
            }
            trojanBridge = bridge
            isActive.set(true)
            AppLogger.i(TAG, "Trojan-TLS connected via Kotlin engine on 127.0.0.1:${settings.socksPort}")
            return settings.socksPort
        }

        // 3. Honest error when VMess/VLESS/SS requires libv2ray.aar
        throw IllegalStateException(
            "V2Ray core (libv2ray.aar) is not bundled yet for $type/${profile.v2rayNetwork.uppercase()}. " +
                "Run the GitHub build workflow with libv2ray.aar enabled, or use Trojan (TCP + TLS)."
        )
    }

    private fun startNativeLibv2ray(configJson: String): Boolean {
        val libClass = Class.forName("libv2ray.Libv2ray")
        val initMethod = libClass.methods.firstOrNull { it.name == "initCoreEnv" && it.parameterTypes.size == 2 }
        initMethod?.invoke(null, context.filesDir.absolutePath, "")

        val newPointMethod = libClass.methods.firstOrNull { it.name == "newV2RayPoint" }
            ?: return false
        val point = newPointMethod.invoke(null, null, false) ?: return false
        v2rayPointInstance = point

        point.javaClass.getMethod("setConfigureFileContent", String::class.java).invoke(point, configJson)
        point.javaClass.getMethod("runLoop", Boolean::class.javaPrimitiveType).invoke(point, false)
        return true
    }

    override fun close() {
        isActive.set(false)
        runCatching { trojanBridge?.close() }
        trojanBridge = null

        val point = v2rayPointInstance
        if (point != null) {
            runCatching {
                point.javaClass.getMethod("stopLoop").invoke(point)
            }
            v2rayPointInstance = null
        }
    }

    companion object {
        private const val TAG = "V2RayTunnelManager"
    }
}
