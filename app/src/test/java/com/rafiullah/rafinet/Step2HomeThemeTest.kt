package com.rafiullah.rafinet

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rafiullah.rafinet.core.model.ServerProfile
import com.rafiullah.rafinet.core.model.ThemeMode
import com.rafiullah.rafinet.core.model.TunnelProtocol
import com.rafiullah.rafinet.core.model.VpnState
import com.rafiullah.rafinet.ui.design.AuroraBackground
import com.rafiullah.rafinet.ui.home.HomeUiState
import com.rafiullah.rafinet.ui.home.ModernHomeContent
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class Step2HomeThemeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleProfile = ServerProfile(
        id = "srv-1",
        name = "Frankfurt Node",
        host = "198.51.100.10",
        port = 443,
        protocol = TunnelProtocol.SSH_TLS,
        lastLatencyMs = 42L
    )

    @Test
    fun auroraLightAndDarkThemes_haveIndependentPalettes() {
        var lightBase = 0L
        var darkBase = 0L
        var lightSurface = 0L
        var darkSurface = 0L

        composeTestRule.setContent {
            RafiNetTheme(themeMode = ThemeMode.LIGHT) {
                lightBase = RafiNetTheme.colors.auroraBaseTop.value.toLong()
                lightSurface = RafiNetTheme.colors.glassSurface.value.toLong()
            }
            RafiNetTheme(themeMode = ThemeMode.DARK) {
                darkBase = RafiNetTheme.colors.auroraBaseTop.value.toLong()
                darkSurface = RafiNetTheme.colors.glassSurface.value.toLong()
            }
        }

        composeTestRule.waitForIdle()
        assertNotEquals(lightBase, darkBase)
        assertNotEquals(lightSurface, darkSurface)
    }

    @Test
    fun modernHome_connectedAuroraLight_compactViewport_rendersAllSections() {
        val state = HomeUiState(
            vpnState = VpnState.CONNECTED,
            activeProfile = sampleProfile,
            hasServers = true,
            publicIp = "203.0.113.42",
            elapsedSeconds = 125L,
            bytesUp = 2048L,
            bytesDown = 8192L,
            recent = listOf(sampleProfile)
        )

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f)
            ) {
                RafiNetTheme(themeMode = ThemeMode.LIGHT) {
                    AuroraBackground(connectedAccent = true)
                    ModernHomeContent(
                        state = state,
                        onConnectToggle = {},
                        onOpenServerPicker = {},
                        onAddServer = {},
                        onOpenLogs = {},
                        onQuickConnect = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_logs_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_power_orb").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("00:02:05", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_server_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun modernHome_emptyDarkRtl_showsAddServerCta() {
        val state = HomeUiState(
            vpnState = VpnState.DISCONNECTED,
            activeProfile = null,
            hasServers = false,
            publicIp = null,
            elapsedSeconds = 0L,
            bytesUp = 0L,
            bytesDown = 0L,
            recent = emptyList()
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                RafiNetTheme(themeMode = ThemeMode.DARK) {
                    AuroraBackground(connectedAccent = false)
                    ModernHomeContent(
                        state = state,
                        onConnectToggle = {},
                        onOpenServerPicker = {},
                        onAddServer = {},
                        onOpenLogs = {},
                        onQuickConnect = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_power_orb").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_add_server_btn").performScrollTo().assertIsDisplayed()
    }
}
