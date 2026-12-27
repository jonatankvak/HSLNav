package com.proj.hslnav.feature.journey

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.testing.fixtures.sampleSimulatedMetroJourney
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class JourneyHistoryScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var uiState: JourneyHistoryUiState by mutableStateOf(JourneyHistoryUiState.Content(emptyList()))
    private var isStarted = false
    private var isRetried = false
    private var openedJourneyId: String? = null

    @Test
    fun emptyHistory_canStartAJourney() {
        showScreen()

        composeRule.onNodeWithText("No journeys yet. Your accepted journeys will appear here.").assertIsDisplayed()
        composeRule.onNodeWithText("Start journey").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(isStarted)
    }

    @Test
    fun populatedHistory_showsStopsAndXpAndClearsOnReset() {
        val journey = sampleSimulatedMetroJourney()
        uiState = JourneyHistoryUiState.Content(listOf(JourneyHistoryEntry(journey, xpEarned = 65)))
        showScreen()

        composeRule.onNodeWithText("1 accepted journey").assertIsDisplayed()
        composeRule.onNode(
            hasText(journey.title) and hasText("2 stops", substring = true) and hasText("+65 XP"),
        ).assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(journey.id, openedJourneyId)

        uiState = JourneyHistoryUiState.Content(emptyList())
        composeRule.onNodeWithText(journey.title).assertDoesNotExist()
    }

    @Test
    fun newJourney_isVisibleAtTheTopOfALongHistory() {
        val entries = List(30) { JourneyHistoryEntry(sampleSimulatedMetroJourney(id = "journey-$it"), xpEarned = 5) }
        uiState = JourneyHistoryUiState.Content(entries)
        showScreen()
        composeRule.waitForIdle()

        val newJourney = sampleSimulatedMetroJourney(id = "new")
        uiState = JourneyHistoryUiState.Content(listOf(JourneyHistoryEntry(newJourney, xpEarned = 65)) + entries)
        composeRule.onNodeWithText("+65 XP", substring = true).assertIsDisplayed()
    }

    @Test
    fun failedHistory_explainsHowToRetry() {
        uiState = JourneyHistoryUiState.Error
        showScreen()

        composeRule.onNodeWithText("Your journeys could not be loaded. Please try again.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(isRetried)
    }

    private fun showScreen() = composeRule.setContent {
        HslNavTheme {
            JourneyHistoryScreen(
                uiState = uiState,
                onStartJourney = { isStarted = true },
                onOpenJourney = { openedJourneyId = it },
                onRetry = { isRetried = true },
            )
        }
    }
}
