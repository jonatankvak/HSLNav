package com.helstop.feature.journey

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
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.maps.toMapData
import com.helstop.core.model.TransitMode
import com.helstop.core.testing.fixtures.sampleLiveTramJourney
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class JourneyDetailScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var isClosed = false
    private var isRetried = false

    private val metro = JourneyDetailSection(
        ride = JourneyRideLabel(TransitMode.METRO, "M1"),
        changeMillis = null,
        stops = listOf(
            JourneyDetailStop("Rautatientori", 0L, isNew = false),
            JourneyDetailStop("Hakaniemi", 4 * 60_000L, isNew = true),
        ),
    )
    private val tram = JourneyDetailSection(
        ride = JourneyRideLabel(TransitMode.TRAM, null),
        changeMillis = 7 * 60_000L,
        stops = listOf(JourneyDetailStop("Karhupuisto", 18 * 60_000L, isNew = true)),
    )
    private val detail = JourneyDetailUiState.Content(
        title = "Rautatientori – Karhupuisto",
        isSimulated = false,
        startedAtEpochMillis = 0L,
        finishedAtEpochMillis = 22 * 60_000L,
        xpEarned = 45,
        rewards = listOf(JourneyRewardLine("2 new stops", 20), JourneyRewardLine("Pasila explored", 25)),
        sections = listOf(metro, tram),
        map = sampleLiveTramJourney().toMapData(),
    )

    @Test
    fun showsRewardsAndEveryRideWithItsStopsAndCloses() {
        showScreen(detail)

        composeRule.onNodeWithText(detail.title).assertIsDisplayed()
        composeRule.onNodeWithText("+45 XP").assertIsDisplayed()
        composeRule.onNodeWithText("22 min", substring = true).assertIsDisplayed()
        listOf(
            hasText("2 new stops") and hasText("+20"),
            hasText("Pasila explored") and hasText("+25"),
            hasText("Metro M1"),
            hasText("Hakaniemi") and hasText("New"),
            hasText("Changed · 7 min"),
            hasText("Tram, not sure which"),
            hasText("Karhupuisto") and hasText("New"),
        ).forEach { row ->
            composeRule.onNode(hasScrollAction()).performScrollToNode(row)
            composeRule.onNode(row).assertIsDisplayed()
        }
        composeRule.onNode(hasText("Rautatientori") and hasText("New")).assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Close").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(isClosed)
    }

    @Test
    fun aJourneyWithoutRidesShowsOnlyItsStops() {
        showScreen(detail.copy(rewards = emptyList(), sections = listOf(metro.copy(ride = null))))

        composeRule.onNodeWithText("Hakaniemi").assertIsDisplayed()
        composeRule.onNodeWithText("Vehicle not known").assertDoesNotExist()
    }

    @Test
    fun namesAndTimesAreNotCutOffWithLargeText() {
        val longName = "Kulosaaren metroasema, pohjoinen sisäänkäynti"
        val stops = listOf(JourneyDetailStop(longName, 0L, isNew = true))
        showScreen(detail.copy(sections = listOf(tram.copy(stops = stops))), fontScale = 2f)

        listOf("+45 XP", "Pasila explored", "Tram, not sure which", longName, "· New").forEach { text ->
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text, substring = true))
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(text, substring = true, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse(text, layouts.single().isCutOff)
        }
    }

    @Test
    fun theMapThatGetsFocusDescribesTheJourney() {
        composeRule.setContent {
            HelStopTheme { JourneyDetailScreen(uiState = detail, onClose = {}, onRetry = {}) }
        }

        composeRule.onNode(hasContentDescription("Map of the journey with 2 places") and isFocusable()).assertExists()
    }

    @Test
    fun aJourneyThatCannotBeLoadedCanBeRetriedAndClosed() {
        showScreen(JourneyDetailUiState.Error)

        composeRule.onNodeWithText("This journey didn’t load").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertTrue(isRetried)
        composeRule.onNodeWithContentDescription("Close").performClick()
        assertTrue(isClosed)
    }

    @Test
    fun loadingIsShownOnlyWhenItTakesLongAndCanBeClosed() {
        composeRule.mainClock.autoAdvance = false
        showScreen(JourneyDetailUiState.Loading)

        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithContentDescription("Loading your journey").assertDoesNotExist()
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithContentDescription("Loading your journey").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close").assertIsDisplayed()
    }

    /** Looks at the lines, because text that is narrower than its space also has a "visual overflow". */
    private val TextLayoutResult.isCutOff: Boolean
        get() = didOverflowHeight ||
            (0 until lineCount).any { line ->
                isLineEllipsized(line) || getLineRight(line) - getLineLeft(line) > size.width + 1
            }

    private fun showScreen(uiState: JourneyDetailUiState, fontScale: Float = 1f) = composeRule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            HelStopTheme {
                JourneyDetailScreen(
                    uiState = uiState,
                    onClose = { isClosed = true },
                    onRetry = { isRetried = true },
                    mapContent = {},
                )
            }
        }
    }
}
