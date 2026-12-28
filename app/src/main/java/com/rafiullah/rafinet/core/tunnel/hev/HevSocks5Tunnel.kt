package com.rafiullah.rafinet.core.tunnel.hev

import android.content.Context
import com.rafiullah.rafinet.core.model.AppLogger
import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bridge and YAML config generator for the native `hev-socks5-tunnel` engine
 * (`hev.htproxy.TProxyService` + `libhev-socks5-tunnel.so`).
 *
 * Uses `mapdns` (fake-IP pool in RFC 2544 range `198.19.0.0/16` with resolver on `198.18.0.1:53`)
 * so DNS lookups are answered locally and the corresponding TCP connection is sent to SOCKS5
 * with the original domain name (ATYP=0x03). This allows full internet access over TCP-only
 * SSH `direct-tcpip` tunnels with zero UDP dependency and zero DNS leaks.
 */
object HevSocks5Tunnel {
    private const val TAG = "HevSocks5Tunnel"
    const val MAP_DNS_ADDRESS = "198.18.0.1"
    const val MAP_DNS_NETWORK = "198.19.0.0"
    const val MAP_DNS_NETMASK = "255.255.0.0"

    private val isNativeLoaded = AtomicBoolean(false)
    private val isRunning = AtomicBoolean(false)

    private var tproxyClass: Class<*>? = null
    private var startMethod: Method? = null
    private var stopMethod: Method? = null
    private var statsMethod: Method? = null

    init {
        loadNativeEngine()
    }

    private fun loadNativeEngine() {
        try {
            // Try official hev-socks5-tunnel AAR wrapper class first
            val clazz = Class.forName("hev.htproxy.TProxyService")
            val start = clazz.methods.firstOrNull {
                it.name == "TProxyStartService" &&
                    it.parameterTypes.size == 2 &&
                    it.parameterTypes[0] == String::class.java &&
                    it.parameterTypes[1] == Int::class.javaPrimitiveType
            }
            val stop = clazz.methods.firstOrNull {
                it.name == "TProxyStopService" && it.parameterTypes.isEmpty()
            }
            val stats = clazz.methods.firstOrNull {
                it.name == "TProxyGetStats" && it.parameterTypes.isEmpty()
            }
            if (start != null && stop != null) {
                tproxyClass = clazz
                startMethod = start
                stopMethod = stop
                statsMethod = stats
                isNativeLoaded.set(true)
                AppLogger.i(TAG, "Native engine hev-socks5-tunnel (TProxyService) ready")
                return
            }
        } catch (t: Throwable) {
            AppLogger.d(TAG, "TProxyService wrapper unavailable: ${t.message}")
        }

        isNativeLoaded.set(false)
        AppLogger.w(TAG, "Native libhev-socks5-tunnel.so is not bundled in this build")
    }

    fun isNativeAvailable(): Boolean = isNativeLoaded.get()

    fun isTunnelRunning(): Boolean = isRunning.get()

    /**
     * Generates standard `hev-socks5-tunnel` YAML configuration file.
     * Enables `mapdns` so domain names pass cleanly over TCP-only SOCKS5/SSH tunnels.
     */
    fun createConfigFile(
        context: Context,
        tunIpv4: String = "10.0.0.2",
        tunIpv6: String = "fc00::2",
        socksPort: Int = 10808,
        mtu: Int = 1400,
        enableMapDns: Boolean = true,
        includeIpv6: Boolean = false
    ): File {
        val configFile = File(context.filesDir, "hev-socks5-tunnel.yml")
        val yaml = buildString {
            appendLine("tunnel:")
            appendLine("  name: tun0")
            appendLine("  mtu: $mtu")
            appendLine("  multi-queue: false")
            appendLine("  ipv4: $tunIpv4")
            if (includeIpv6 && tunIpv6.isNotBlank()) {
                appendLine("  ipv6: '$tunIpv6'")
            }
            appendLine("socks5:")
            appendLine("  port: $socksPort")
            appendLine("  address: '127.0.0.1'")
            appendLine("  udp: 'tcp'")
            if (enableMapDns) {
                appendLine("mapdns:")
                appendLine("  address: $MAP_DNS_ADDRESS")
                appendLine("  port: 53")
                appendLine("  network: $MAP_DNS_NETWORK")
                appendLine("  netmask: $MAP_DNS_NETMASK")
                appendLine("  cache-size: 10000")
            }
            appendLine("misc:")
            appendLine("  task-stack-size: 81920")
            appendLine("  connect-timeout: 10000")
            appendLine("  read-write-timeout: 60000")
            appendLine("  limit-nofile: 65535")
            appendLine("  log-file: stderr")
            appendLine("  log-level: warn")
        }
        configFile.writeText(yaml)
        AppLogger.d(TAG, "Wrote hev-socks5 config to ${configFile.absolutePath}")
        return configFile
    }

    fun startTunnel(configFile: File, tunFd: Int): Boolean {
        val start = startMethod
        if (!isNativeLoaded.get() || start == null) {
            return false
        }
        return try {
            val result = start.invoke(null, configFile.absolutePath, tunFd)
            val ok = when (result) {
                is Boolean -> result
                is Number -> result.toInt() == 0
                else -> true
            }
            isRunning.set(ok)
            if (ok) {
                AppLogger.i(TAG, "hev-socks5-tunnel started on fd $tunFd")
            } else {
                AppLogger.e(TAG, "hev-socks5-tunnel start returned false")
            }
            ok
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            AppLogger.e(TAG, "Failed starting hev-socks5-tunnel: ${cause.message}", cause)
            isRunning.set(false)
            false
        }
    }

    /**
     * Returns `[txPackets, txBytes, rxPackets, rxBytes]` if supported by the loaded native engine.
     */
    fun getStats(): LongArray? {
        val method = statsMethod ?: return null
        if (!isRunning.get()) return null
        return try {
            method.invoke(null) as? LongArray
        } catch (_: Throwable) {
            null
        }
    }

    fun stopTunnel() {
        val stop = stopMethod
        if (isRunning.getAndSet(false) && isNativeLoaded.get() && stop != null) {
            try {
                stop.invoke(null)
                AppLogger.i(TAG, "hev-socks5-tunnel stopped")
            } catch (t: Throwable) {
                val cause = t.cause ?: t
                AppLogger.e(TAG, "Error stopping hev-socks5-tunnel: ${cause.message}", cause)
            }
        }
    }
}
