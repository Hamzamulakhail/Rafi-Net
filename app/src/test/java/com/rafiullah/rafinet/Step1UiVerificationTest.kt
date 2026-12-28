package com.rafiullah.rafinet

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rafiullah.rafinet.ui.MainAppScreen
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.Screen
import com.rafiullah.rafinet.ui.screens.SettingsScreen
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
class Step1UiVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun floatingBottomNav_rendersAllFiveTabsInLtrAnd130PercentFontScale() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f)
            ) {
                RafiNetTheme {
                    MainAppScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("main_bottom_nav").assertIsDisplayed()
        composeTestRule.onNodeWithText("Home", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Servers", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Speed", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Leak", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings", useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_speed_test").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("speed_test_gauge").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_leak").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("run_leak_test_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_dns_provider_row").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun floatingBottomNav_rendersCleanlyInRtl() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                RafiNetTheme {
                    MainAppScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("main_bottom_nav").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_servers").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("server_search_input").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_opensDnsPickerAndShowsIpv6Protection() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)
        viewModel.navigateTo(Screen.SETTINGS)

        composeTestRule.setContent {
            RafiNetTheme {
                SettingsScreen(viewModel = viewModel)
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("IPv6 protection", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_dns_provider_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dns_option_cloudflare").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dns_option_google").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dns_option_quad9").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dns_option_dns_over_https").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dns_option_custom").assertIsDisplayed()
    }
}
