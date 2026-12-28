package com.rafiullah.rafinet

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.rafiullah.rafinet.core.model.ThemeMode
import com.rafiullah.rafinet.ui.MainAppScreen
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.Screen
import com.rafiullah.rafinet.ui.screens.OnboardingScreen
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Hold splash screen with a strict 2-second timeout so it can never hang forever
        val startTime = System.currentTimeMillis()
        splashScreen.setKeepOnScreenCondition {
            val isResolving = viewModel.onboardingDone.value == null
            val isWithinTimeout = (System.currentTimeMillis() - startTime) < 2000L
            isResolving && isWithinTimeout
        }

        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val onboardingDone by viewModel.onboardingDone.collectAsState()

            val isDark = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            // Dynamic System Bar Edge-To-Edge styling: dark system bars with light icons in dark mode, light system bars with dark icons in light mode
            val barStyle = if (isDark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            }
            enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)

            // Handle FLAG_SECURE screenshot prevention
            if (settings.preventScreenshots) {
                window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }

            RafiNetTheme(themeMode = settings.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (onboardingDone == false) {
                        OnboardingScreen(
                            onComplete = { viewModel.setOnboardingCompleted(true) },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // Render MainAppScreen when onboarding is complete or loading fallback
                        MainAppScreen(
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val uri: Uri? = intent.data ?: intent.clipData?.getItemAt(0)?.uri

        if (action == Intent.ACTION_VIEW || action == Intent.ACTION_SEND) {
            if (uri != null) {
                val profile = viewModel.importProfileFromUri(this, uri)
                if (profile != null) {
                    viewModel.navigateTo(Screen.SERVERS)
                }
            } else if (intent.hasExtra(Intent.EXTRA_TEXT)) {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
                val profile = viewModel.importProfileFromString(text)
                if (profile != null) {
                    viewModel.navigateTo(Screen.SERVERS)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkSystemKillSwitch()

        if (viewModel.settings.value.overrideGpsLocation) {
            val isDev = viewModel.mockLocationManager.isDeveloperOptionsEnabled()
            val isAppSelected = viewModel.mockLocationManager.isMockLocationAppSelected()
            val hasLocPerm = viewModel.mockLocationManager.hasLocationPermission()
            if (!isDev || !isAppSelected || !hasLocPerm) {
                viewModel.updateGpsOverride(false)
            } else {
                viewModel.ensureMockLocationActiveOnResume()
            }
        }
    }
}
