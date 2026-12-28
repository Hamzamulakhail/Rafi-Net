package com.rafiullah.rafinet.core.tunnel.hev

import android.content.Context
import com.rafiullah.rafinet.core.model.AppLogger
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * JNI Bridge and Configuration Generator for hev-socks5-tunnel.
 * Converts raw TUN interface packets to SOCKS5 TCP/UDP streams natively.
 */
object HevSocks5Tunnel {
    private const val TAG = "HevSocks5Tunnel"
    private val isNativeLoaded = AtomicBoolean(false)
    private val isRunning = AtomicBoolean(false)

    init {
        try {
            System.loadLibrary("hev-socks5-tunnel")
            isNativeLoaded.set(true)
            AppLogger.i(TAG, "Native library 'hev-socks5-tunnel' loaded successfully")
        } catch (t: Throwable) {
            AppLogger.d(TAG, "hev-socks5-tunnel native .so not present in runtime: ${t.message}; using pure Kotlin packet router")
            isNativeLoaded.set(false)
        }
    }

    fun isNativeAvailable(): Boolean = isNativeLoaded.get()

    /**
     * Generates standard hev-socks5-tunnel YAML configuration file.
     */
    fun createConfigFile(
        context: Context,
        tunIpv4: String = "10.0.0.2",
        tunIpv6: String = "fc00::2",
        socksPort: Int = 10808,
        mtu: Int = 1400
    ): File {
        val configFile = File(context.filesDir, "hev-socks5-tunnel.yml")
        val yaml = buildString {
            appendLine("tunnel:")
            appendLine("  name: tun0")
            appendLine("  mtu: $mtu")
            appendLine("  ipv4: $tunIpv4")
            appendLine("  ipv6: '$tunIpv6'")
            appendLine("socks5:")
            appendLine("  port: $socksPort")
            appendLine("  address: '127.0.0.1'")
            appendLine("  udp: 'tcp'")
            appendLine("misc:")
            appendLine("  task-stack-size: 81920")
            appendLine("  connect-timeout: 5000")
            appendLine("  read-write-timeout: 60000")
            appendLine("  limit-nofile: 65535")
        }
        configFile.writeText(yaml)
        AppLogger.d(TAG, "Wrote hev-socks5 config to ${configFile.absolutePath}")
        return configFile
    }

    fun startTunnel(configFile: File, tunFd: Int): Boolean {
        if (!isNativeLoaded.get()) {
            return false
        }
        return try {
            val res = nativeInit(configFile.absolutePath, tunFd)
            if (res == 0) {
                nativeStart()
                isRunning.set(true)
                AppLogger.i(TAG, "hev-socks5-tunnel started on fd $tunFd")
                true
            } else {
                AppLogger.e(TAG, "hev-socks5-tunnel nativeInit failed with code $res")
                false
            }
        } catch (t: Throwable) {
            AppLogger.e(TAG, "Failed starting hev-socks5-tunnel: ${t.message}", t)
            false
        }
    }

    fun stopTunnel() {
        if (isRunning.getAndSet(false) && isNativeLoaded.get()) {
            try {
                nativeStop()
                AppLogger.i(TAG, "hev-socks5-tunnel stopped")
            } catch (t: Throwable) {
                AppLogger.e(TAG, "Error stopping hev-socks5-tunnel: ${t.message}", t)
            }
        }
    }

    // JNI Signatures matching hev-socks5-tunnel Android bindings
    private external fun nativeInit(configPath: String, tunFd: Int): Int
    private external fun nativeStart()
    private external fun nativeStop()
}
