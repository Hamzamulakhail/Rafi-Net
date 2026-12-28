package com.rafiullah.rafinet.core.model

import android.graphics.drawable.Drawable

data class InstalledApp(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean = false,
    val isSelected: Boolean = false,
    val icon: Drawable? = null
)
