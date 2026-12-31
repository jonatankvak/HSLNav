package com.proj.hslnav.feature.journey

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
import org.junit.Assert.assertFalse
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
    fun aRideOnAnUnknownVehicleShowsNoModeAndASingleStopOnce() {
        val detail = JourneyHistoryEntry(sampleLiveTramJourney(), xpEarned = 65).toDetail()
        val ride = JourneyDetailRide(null, null, "Kamppi", "Kamppi", 0L, 0L)
        showScreen(detail.copy(rides = listOf(ride)))

        composeRule.onNode(hasText("Kamppi") and hasText("Vehicle not known · ", substring = true))
            .assertIsDisplayed()
        composeRule.onNodeWithText("Tram").assertDoesNotExist()
        composeRule.onNodeWithText("Kamppi – Kamppi").assertDoesNotExist()
    }

    @Test
    fun namesAndTimesAreNotCutOffWithLargeText() {
        val detail = JourneyHistoryEntry(sampleLiveTramJourney(), xpEarned = 65).toDetail()
        val ride = JourneyDetailRide(null, null, "Lasipalatsi", "Rautatientori", 0L, 60 * 60_000L)
        val stop = JourneyDetailStop("Kulosaaren metroasema, pohjoinen sisäänkäynti", 0L)
        val metro = ride.copy(TransitMode.METRO, "M1", "Rautatientorin metroasema", "Helsingin yliopiston metroasema")
        showScreen(detail.copy(rides = listOf(ride, metro), stops = listOf(stop)), fontScale = 2f)

        listOf("Vehicle not known", metro.toName, stop.name).forEach { text ->
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text, substring = true))
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(text, substring = true, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse(text, layouts.single().hasVisualOverflow)
        }
    }

    @Test
    fun theMapThatGetsFocusDescribesTheJourney() {
        val detail = JourneyHistoryEntry(sampleLiveTramJourney(), xpEarned = 65).toDetail()
        composeRule.setContent { HslNavTheme { JourneyDetailScreen(uiState = detail, onClose = {}) } }

        composeRule.onNode(hasContentDescription("Map of the journey with 2 places") and isFocusable()).assertExists()
    }

    @Test
    fun aJourneyThatCannotBeLoadedCanBeClosed() {
        showScreen(JourneyDetailUiState.Error)

        composeRule.onNodeWithText("Journey unavailable").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close").performClick()
        assertTrue(isClosed)
    }

    private fun showScreen(uiState: JourneyDetailUiState, fontScale: Float = 1f) = composeRule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            HslNavTheme {
                JourneyDetailScreen(uiState = uiState, onClose = { isClosed = true }, mapContent = {})
            }
        }
    }
}
