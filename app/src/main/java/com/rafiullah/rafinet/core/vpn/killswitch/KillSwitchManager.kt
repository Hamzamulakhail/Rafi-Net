package com.rafiullah.rafinet.core.vpn.killswitch

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import com.rafiullah.rafinet.core.model.AppLogger

class KillSwitchManager(private val context: Context) {

    /**
     * Checks if Always-On VPN is configured for this application.
     */
    fun isAlwaysOnVpnActive(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                // Note: Direct query of always-on package name
                // On standard Android Q+, reflection or system settings query:
                val alwaysOnPackage = Settings.Secure.getString(
                    context.contentResolver,
                    "always_on_vpn_app"
                )
                alwaysOnPackage == context.packageName
            } else {
                false
            }
        } catch (e: Exception) {
            AppLogger.d(TAG, "Cannot read always_on_vpn_app setting: ${e.message}")
            false
        }
    }

    /**
     * Checks if "Block connections without VPN" (lockdown mode) is enabled.
     */
    fun isLockdownVpnEnabled(): Boolean {
        return try {
            val lockdown = Settings.Secure.getInt(
                context.contentResolver,
                "always_on_vpn_lockdown",
                0
            )
            lockdown == 1 && isAlwaysOnVpnActive()
        } catch (e: Exception) {
            AppLogger.d(TAG, "Cannot read always_on_vpn_lockdown setting: ${e.message}")
            false
        }
    }

    /**
     * Returns Intent to open the Android system VPN settings page.
     */
    fun createVpnSettingsIntent(): Intent {
        return Intent(Settings.ACTION_VPN_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun getVpnSettingsIntent(): Intent = createVpnSettingsIntent()

    companion object {
        private const val TAG = "KillSwitchManager"
    }
}
