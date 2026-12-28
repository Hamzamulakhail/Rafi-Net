package com.rafiullah.rafinet.core.location

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

object OemBatteryHelper {

    fun getOemName(): String {
        return Build.MANUFACTURER.uppercase()
    }

    fun isOemWithAggressiveKillers(): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return manufacturer.contains("xiaomi") ||
                manufacturer.contains("redmi") ||
                manufacturer.contains("poco") ||
                manufacturer.contains("huawei") ||
                manufacturer.contains("honor") ||
                manufacturer.contains("oppo") ||
                manufacturer.contains("realme") ||
                manufacturer.contains("vivo") ||
                manufacturer.contains("samsung") ||
                manufacturer.contains("oneplus")
    }

    fun getOemInstructions(): List<String> {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return when {
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> listOf(
                "1. Open Security App -> Permissions -> Autostart.",
                "2. Enable Autostart toggle for RafiNet.",
                "3. Go to Battery saver -> Choose apps -> RafiNet -> Select 'No restrictions'."
            )
            manufacturer.contains("huawei") || manufacturer.contains("honor") -> listOf(
                "1. Open Settings -> Battery -> App launch.",
                "2. Find RafiNet and set to 'Manage manually'.",
                "3. Enable 'Auto-launch', 'Secondary launch', and 'Run in background'."
            )
            manufacturer.contains("oppo") || manufacturer.contains("realme") -> listOf(
                "1. Open Settings -> Battery -> Custom Power Consumption Protection.",
                "2. Select RafiNet and choose 'Allow Background Running'.",
                "3. Enable Autostart in Privacy / Startup Manager."
            )
            manufacturer.contains("vivo") -> listOf(
                "1. Open Settings -> Battery -> High background power consumption.",
                "2. Enable high power consumption toggle for RafiNet.",
                "3. Allow Autostart in iManager app."
            )
            manufacturer.contains("samsung") -> listOf(
                "1. Open Settings -> Device Care -> Battery -> Background usage limits.",
                "2. Ensure RafiNet is added to 'Never sleeping apps'.",
                "3. Disable 'Put unused apps to sleep'."
            )
            else -> listOf(
                "1. Open System Settings -> Apps -> RafiNet -> Battery.",
                "2. Select 'Unrestricted' battery usage."
            )
        }
    }

    fun getOemAutostartIntent(): Intent? {
        val manufacturer = Build.MANUFACTURER.lowercase()
        val intentList = mutableListOf<Intent>()

        if (manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco")) {
            intentList.add(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
        }
        if (manufacturer.contains("huawei") || manufacturer.contains("honor")) {
            intentList.add(Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")))
            intentList.add(Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")))
        }
        if (manufacturer.contains("oppo") || manufacturer.contains("realme")) {
            intentList.add(Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")))
        }
        if (manufacturer.contains("vivo")) {
            intentList.add(Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")))
        }

        for (intent in intentList) {
            try {
                return intent
            } catch (_: Exception) {}
        }
        return null
    }
}
