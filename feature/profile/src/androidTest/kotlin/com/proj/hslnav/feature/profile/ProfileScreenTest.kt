package com.proj.hslnav.feature.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.testing.fixtures.samplePlayerProgression
import com.proj.hslnav.core.testing.fixtures.samplePopulatedPlayerProgression
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProfileScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var uiState: ProfileUiState by mutableStateOf(ProfileUiState.Content(samplePlayerProgression()))
    private var resetFailed by mutableStateOf(false)
    private var isResetting by mutableStateOf(false)
    private var resetCount = 0
    private var retryCount = 0

    @Test
    fun emptyProfile_showsLevelOneAndNothingToReset() {
        showScreen()

        composeRule.onNode(hasText("Level 1") and hasText("0 XP in total")).assertIsDisplayed()
        composeRule.onNodeWithText("Accept your first journey", substring = true).assertIsDisplayed()
        composeRule.onNode(hasText("First Ride") and hasStateDescription("Locked")).assertExists()
        composeRule.onNodeWithText("Reset all progress").assertDoesNotExist()
    }

    @Test
    fun populatedProfile_showsProgressFromTheProgression() {
        val progression = samplePopulatedPlayerProgression()
        uiState = ProfileUiState.Content(progression)
        showScreen()

        composeRule.onNodeWithText("${progression.totalXp} XP in total").assertIsDisplayed()
        composeRule.onNode(hasText("Stops and stations") and hasText("2")).assertExists()
        composeRule.onNode(
            hasText("Metro") and hasText("2 / 2") and hasProgressBarRangeInfo(ProgressBarRangeInfo(1f, 0f..1f)),
        ).assertExists()
        composeRule.onNodeWithText("Bus").assertDoesNotExist()
        composeRule.onNode(hasText("Central Helsinki") and hasText("2 / 24")).assertExists()
        composeRule.onNode(hasText("First Ride") and hasStateDescription("Unlocked")).assertExists()
    }

    @Test
    fun reset_needsConfirmationAndReturnsToTheEmptyProfile() {
        uiState = ProfileUiState.Content(samplePopulatedPlayerProgression())
        showScreen()

        composeRule.onNodeWithText("Reset all progress").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Keep my progress").performClick()
        composeRule.onNodeWithText("Reset all progress?").assertDoesNotExist()
        assertEquals(0, resetCount)

        composeRule.onNodeWithText("Reset all progress").performClick()
        composeRule.onNodeWithText("Delete everything").performClick()
        assertEquals(1, resetCount)
        composeRule.onNodeWithText("0 XP in total").assertExists()
        composeRule.onNodeWithText("Reset all progress").assertDoesNotExist()
    }

    @Test
    fun failedReset_showsAMessageAndKeepsProgress() {
        uiState = ProfileUiState.Content(samplePopulatedPlayerProgression())
        resetFailed = true
        showScreen()

        composeRule.onNodeWithText("Your progress could not be reset. Please try again.").performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Reset all progress").assertExists()
    }

    @Test
    fun resettingInProgress_disablesResetButton() {
        uiState = ProfileUiState.Content(samplePopulatedPlayerProgression())
        isResetting = true
        showScreen()

        composeRule.onNodeWithText("Resetting…")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun failedProfile_showsRetryAction() {
        uiState = ProfileUiState.Error
        showScreen()

        composeRule.onNodeWithText("Your progress could not be loaded. Please try again.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Retry")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, retryCount)
    }

    private fun showScreen() = composeRule.setContent {
        HslNavTheme {
            ProfileScreen(
                uiState = uiState,
                resetFailed = resetFailed,
                isResetting = isResetting,
                onRetry = { retryCount++ },
                onResetProgress = {
                    resetCount++
                    uiState = ProfileUiState.Content(samplePlayerProgression())
                },
            )
        }
    }
}
