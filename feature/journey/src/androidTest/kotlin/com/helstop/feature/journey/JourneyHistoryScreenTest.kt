package com.helstop.feature.journey

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.model.TransitMode
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class JourneyHistoryScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var uiState: JourneyHistoryUiState by mutableStateOf(JourneyHistoryUiState.Content(emptyList()))
    private var isRetried = false
    private var isExploreOpened = false
    private var openedJourneyId: String? = null

    private val journey = JourneyHistoryItem(
        id = "journey",
        title = "Rautatientori – Karhupuisto",
        startedAtEpochMillis = startOf(2027, 1),
        rides = listOf(JourneyRideLabel(TransitMode.METRO, "M1"), JourneyRideLabel(TransitMode.TRAM, "3")),
        stopCount = 5,
        foundText = "4 new stops · Kallio & Sörnäinen explored",
        xpEarned = 105,
    )

    @Test
    fun emptyHistory_leadsToExplore() {
        showScreen()

        composeRule.onNodeWithText("Your first journey goes here").assertIsDisplayed()
        composeRule.onNodeWithText("Go to Explore").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(isExploreOpened)
    }

    @Test
    fun aRow_saysWhatWasRiddenAndFoundAndOpensTheDetails() {
        uiState = JourneyHistoryUiState.Content(listOf(journey))
        showScreen()

        composeRule.onNode(
            hasText(journey.title) and hasText("5 stops", substring = true) and
                hasText("4 new stops · Kallio & Sörnäinen explored") and hasText("+105 XP") and
                hasContentDescription("Metro M1, Tram 3"),
        ).assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(journey.id, openedJourneyId)

        uiState = JourneyHistoryUiState.Content(emptyList())
        composeRule.onNodeWithText(journey.title).assertDoesNotExist()
    }

    @Test
    fun journeys_areUnderTheirMonth() {
        uiState = JourneyHistoryUiState.Content(
            listOf(journey, journey.copy(id = "older", startedAtEpochMillis = startOf(2026, 12))),
        )
        showScreen()

        composeRule.onNodeWithText("2027", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("2026", substring = true).assertIsDisplayed()
    }

    @Test
    fun newJourney_isVisibleAtTheTopOfALongHistory() {
        val journeys = List(30) { journey.copy(id = "journey-$it", xpEarned = 5) }
        uiState = JourneyHistoryUiState.Content(journeys)
        showScreen()
        composeRule.waitForIdle()

        uiState = JourneyHistoryUiState.Content(listOf(journey.copy(id = "new", xpEarned = 65)) + journeys)
        composeRule.onNodeWithText("+65 XP", substring = true).assertIsDisplayed()
    }

    @Test
    fun largeText_leavesOutTheBadgeButNotTheXpOrTheSpokenRides() {
        uiState = JourneyHistoryUiState.Content(listOf(journey))
        showScreen(fontScale = 2f)

        composeRule.onNode(
            hasText(journey.title) and hasText("+105 XP") and
                hasContentDescription("Metro M1, Tram 3", substring = true),
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Metro M1, Tram 3", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun loading_isShownOnlyWhenItTakesLong() {
        uiState = JourneyHistoryUiState.Loading
        composeRule.mainClock.autoAdvance = false
        showScreen()

        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithContentDescription("Loading your journeys").assertDoesNotExist()
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithContentDescription("Loading your journeys").assertIsDisplayed()
    }

    @Test
    fun failedHistory_canBeRetriedWithLargeText() {
        uiState = JourneyHistoryUiState.Error
        showScreen(fontScale = 2f)

        composeRule.onNodeWithText("Your journeys didn’t load").assertExists()
        composeRule.onNodeWithText("Try again").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(isRetried)
    }

    private fun startOf(year: Int, month: Int): Long =
        LocalDate.of(year, month, 1).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun showScreen(fontScale: Float = 1f) = composeRule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            HelStopTheme {
                JourneyHistoryScreen(
                    uiState = uiState,
                    onOpenJourney = { openedJourneyId = it },
                    onGoToExplore = { isExploreOpened = true },
                    onRetry = { isRetried = true },
                )
            }
        }
    }
}
