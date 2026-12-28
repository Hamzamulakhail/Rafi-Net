package com.rafiullah.rafinet

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.screens.ServerEditorScreen
import com.rafiullah.rafinet.ui.theme.RafiNetTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ServerEditorDropdownTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testLevel1AndLevel2DropdownsAndVisibleFields() {
        val app = ApplicationProvider.getApplicationContext() as RafiNetApp
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            RafiNetTheme {
                ServerEditorScreen(viewModel = viewModel)
            }
        }

        // 1. Assert Level 1 card exists and click it
        composeTestRule.onNodeWithTag("level1_protocol_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("level1_protocol_card").performClick()

        // Select SSH
        composeTestRule.onNodeWithTag("level1_option_SSH", useUnmergedTree = true).performClick()
        composeTestRule.onNodeWithTag("selected_level1_text", useUnmergedTree = true).assertTextEquals("SSH")

        // 2. Open Level 2 dropdown
        composeTestRule.onNodeWithTag("level2_type_card").performScrollTo().assertIsDisplayed().performClick()

        // Select SSH + HTTP Payload and assert payload fields are visible
        composeTestRule.onNodeWithTag("level2_option_SSH + HTTP Payload", useUnmergedTree = true).performClick()
        composeTestRule.onNodeWithTag("selected_level2_text", useUnmergedTree = true).assertTextEquals("SSH + HTTP Payload")
        composeTestRule.onNodeWithTag("custom_payload_input").performScrollTo().assertIsDisplayed()

        // 3. Re-open Level 2 dropdown and select SSH + SNI
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("level2_type_card").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("level2_option_SSH + SNI", useUnmergedTree = true).performClick()
        composeTestRule.onNodeWithTag("selected_level2_text", useUnmergedTree = true).assertTextEquals("SSH + SNI")
        composeTestRule.onNodeWithTag("sni_input_field").performScrollTo().assertIsDisplayed()
    }
}
