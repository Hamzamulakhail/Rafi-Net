package com.rafiullah.rafinet.core.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.rafiullah.rafinet.RafiNetApp
import com.rafiullah.rafinet.core.model.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        AppLogger.i("BootReceiver", "Received broadcast: $action")

        if (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            val pendingResult = goAsync()
            val app = context.applicationContext as? RafiNetApp
            if (app == null) {
                pendingResult.finish()
                return
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val settings = app.settingsRepository.getSettings()
                    if (settings.autoConnectOnBoot && VpnService.prepare(context) == null) {
                        AppLogger.i("BootReceiver", "Auto-connect on boot is enabled. Starting VPN...")
                        RafiNetVpnService.start(context)
                    }
                } catch (e: Exception) {
                    AppLogger.w("BootReceiver", "Boot auto-connect skipped: ${e.message}")
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
