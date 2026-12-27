package com.proj.hslnav.feature.journey

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class JourneyDetailScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var isClosed = false

    @Test
    fun showsRidesStopsAndXpAndCloses() {
        val detail = JourneyHistoryEntry(sampleLiveTramJourney(), xpEarned = 65).toDetail()
        val ride = JourneyDetailRide(TransitMode.TRAM, "4", "Lasipalatsi", "Rautatientori", 0L, 60_000L)
        showScreen(detail.copy(rides = listOf(ride)))

        composeRule.onNodeWithText(detail.title).assertIsDisplayed()
        composeRule.onNodeWithText("+65 XP").assertIsDisplayed()
        composeRule.onNodeWithText("1 ride").assertIsDisplayed()
        composeRule.onNode(hasText("Lasipalatsi – Rautatientori") and hasText("4 · ", substring = true))
            .assertIsDisplayed()
        composeRule.onNodeWithText("2 stops").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(isClosed)
    }

    @Test
    fun aJourneyThatCannotBeLoadedCanBeClosed() {
        showScreen(JourneyDetailUiState.Error)

        composeRule.onNodeWithText("Journey unavailable").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close").performClick()
        assertTrue(isClosed)
    }

    private fun showScreen(uiState: JourneyDetailUiState) = composeRule.setContent {
        HslNavTheme {
            JourneyDetailScreen(uiState = uiState, onClose = { isClosed = true }, mapContent = {})
        }
    }
}
