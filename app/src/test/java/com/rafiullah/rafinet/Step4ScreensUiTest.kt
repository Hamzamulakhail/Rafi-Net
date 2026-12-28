package com.rafiullah.rafinet

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rafiullah.rafinet.core.model.ThemeMode
import com.rafiullah.rafinet.ui.MainAppScreen
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.Screen
import com.rafiullah.rafinet.ui.design.AuroraBackground
import com.rafiullah.rafinet.ui.screens.LeakTestScreen
import com.rafiullah.rafinet.ui.screens.LogsScreen
import com.rafiullah.rafinet.ui.screens.OnboardingScreen
import com.rafiullah.rafinet.ui.screens.SelfCheckScreen
import com.rafiullah.rafinet.ui.screens.ServerEditorScreen
import com.rafiullah.rafinet.ui.screens.ServersScreen
import com.rafiullah.rafinet.ui.screens.SpeedTestScreen
import com.rafiullah.rafinet.ui.screens.SplitTunnelingScreen
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class Step4ScreensUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun onboardingScreen_rendersAllPagesAndCompletes_at130PercentFontScale() {
        var completed = false
        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f)
            ) {
                RafiNetTheme(themeMode = ThemeMode.LIGHT) {
                    OnboardingScreen(onComplete = { completed = true })
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onboarding_skip_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_continue_btn").assertIsDisplayed()

        repeat(4) {
            composeTestRule.onNodeWithTag("onboarding_continue_btn").performClick()
            composeTestRule.waitForIdle()
        }
        assertTrue(completed)
    }

    @Test
    fun serversScreen_rendersFilterPillsAndActions_inRtlDark130FontScale() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f),
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                RafiNetTheme(themeMode = ThemeMode.DARK) {
                    AuroraBackground()
                    ServersScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("server_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ping_all_servers_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("server_filter_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("server_filter_favorites").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("server_filter_wireguard").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_server_fab").assertIsDisplayed()
    }

    @Test
    fun serverEditor_omitsDeadEndV2RayOption_andBackNavigatesToServers() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)
        viewModel.navigateTo(Screen.SERVER_EDITOR)

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f)
            ) {
                RafiNetTheme(themeMode = ThemeMode.LIGHT) {
                    AuroraBackground()
                    ServerEditorScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("level1_protocol_card").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("level1_option_SSH").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("V2Ray (Coming Soon)", useUnmergedTree = true).assertCountEquals(0)
        composeTestRule.onNodeWithTag("level1_option_SSH").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_back_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(Screen.SERVERS, viewModel.currentScreen.value)
    }

    @Test
    fun speedAndLeakScreens_renderBentoCardsAndControls_at130PercentFontScale() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f),
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                RafiNetTheme(themeMode = ThemeMode.LIGHT) {
                    AuroraBackground()
                    SpeedTestScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("speed_test_gauge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_speed_test_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun leakTestScreen_rendersDiagnosticCards_inDark130FontScale() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f)
            ) {
                RafiNetTheme(themeMode = ThemeMode.DARK) {
                    AuroraBackground()
                    LeakTestScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("run_leak_test_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Public IPv4 Address", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun logsAndSplitTunnelAndSelfCheckScreens_workInRtlDark130AndNavigateBackToSettings() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)
        viewModel.navigateTo(Screen.LOGS)

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f),
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                RafiNetTheme(themeMode = ThemeMode.DARK) {
                    MainAppScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("logs_copy_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("logs_share_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("logs_clear_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("logs_tab_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("logs_tab_1").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("logs_back_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(Screen.SETTINGS, viewModel.currentScreen.value)

        // Switch to Split Tunneling and test mode cards + scrollable filter chips + back
        viewModel.navigateTo(Screen.SPLIT_TUNNEL)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("split_mode_include").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("split_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("split_filter_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("split_filter_3").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("split_select_all_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("split_clear_all_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("split_tunnel_back_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(Screen.SETTINGS, viewModel.currentScreen.value)
    }

    @Test
    fun selfCheckScreen_rendersVerdictAndProbeHarness_at130PercentFontScale() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(currentDensity.density, fontScale = 1.3f)
            ) {
                RafiNetTheme(themeMode = ThemeMode.LIGHT) {
                    AuroraBackground()
                    SelfCheckScreen(viewModel = viewModel)
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Hardening Self-Check Results", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("self_check_probe_btn").performScrollTo().assertIsDisplayed()
    }
}
