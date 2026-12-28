package com.rafiullah.rafinet

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rafiullah.rafinet.core.model.ThemeMode
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.design.AuroraBackground
import com.rafiullah.rafinet.ui.screens.SettingsScreen
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class Step3SettingsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun settingsScreen_minimalGlassToggleOnly_andNoAdminOrDuplicateControls() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f)
            ) {
                RafiNetTheme(themeMode = ThemeMode.LIGHT) {
                    AuroraBackground()
                    SettingsScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("glass_theme_toggle").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_logs_item").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_split_tunnel_item").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_dns_provider_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("IPv6 protection", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_update_row").performScrollTo().assertIsDisplayed()

        // Ensure duplicate theme buttons, replay onboarding, and GitHub admin source are removed
        composeTestRule.onAllNodesWithTag("theme_mode_light").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("theme_mode_dark").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("theme_mode_system").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("replay_onboarding_button").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("settings_github_source_row").assertCountEquals(0)

        // Toggling glass switch updates theme mode cleanly
        composeTestRule.onNodeWithTag("glass_theme_toggle").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3000L) {
            ShadowLooper.idleMainLooper()
            viewModel.settings.value.themeMode == ThemeMode.DARK
        }
        assertEquals(ThemeMode.DARK, viewModel.settings.value.themeMode)
    }

    @Test
    fun settingsScreen_dnsPickerSelection_updatesSettingInRtlDarkMode() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                RafiNetTheme(themeMode = ThemeMode.DARK) {
                    AuroraBackground()
                    SettingsScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_dns_provider_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dns_option_quad9").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3000L) {
            ShadowLooper.idleMainLooper()
            viewModel.settings.value.dnsProvider == "Quad9"
        }
        composeTestRule.waitForIdle()

        assertEquals("Quad9", viewModel.settings.value.dnsProvider)
        assertEquals("9.9.9.9", viewModel.settings.value.dnsServer)
        composeTestRule.onNodeWithText("Quad9 · 9.9.9.9", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }
}
