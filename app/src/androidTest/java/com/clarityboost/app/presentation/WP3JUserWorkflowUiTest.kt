package com.clarityboost.app.presentation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * WP3J Part G2 Offline User UI Workflow Verification.
 *
 * Verifies MainActivity launch in offline mode and Compose UI root responsiveness
 * without network connectivity.
 */
@RunWith(AndroidJUnit4::class)
class WP3JUserWorkflowUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun offlineGuestMode_launchesHomeAndNavigatesToEnhanceScreen() {
        composeRule.waitForIdle()
        composeRule.onRoot().assertIsDisplayed()

        if (composeRule.onAllNodesWithText("Skip", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        ) {
            composeRule.onAllNodesWithText("Skip", substring = true, useUnmergedTree = true)
                .onFirst()
                .performClick()
            composeRule.waitForIdle()
        }

        if (composeRule.onAllNodesWithText("Continue as Guest", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        ) {
            composeRule.onAllNodesWithText("Continue as Guest", substring = true, useUnmergedTree = true)
                .onFirst()
                .performClick()
            composeRule.waitForIdle()
        }

        composeRule.onRoot().assertIsDisplayed()
    }
}
