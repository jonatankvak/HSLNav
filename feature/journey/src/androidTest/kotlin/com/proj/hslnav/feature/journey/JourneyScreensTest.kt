package com.proj.hslnav.feature.journey

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.simulated.BundledSimulatedJourneyAssetSource
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.testing.fixtures.sampleHelsinkiTerritories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class JourneyScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val simulatedJourneys = runBlocking {
        BundledSimulatedJourneyAssetSource(Dispatchers.Unconfined).getSimulatedJourneys()
    }
    private val ferryJourney = simulatedJourneys.first { it.stops.size == 2 }
    private val journey = JourneyUiState(ferryJourney, pathIndex = ferryJourney.path.lastIndex).toJourney("journey", 0)
    private val rewards = ProgressionEngine.summarizeJourneyRewards(
        priorJourneys = emptyList(),
        acceptedJourney = journey,
        territories = sampleHelsinkiTerritories(),
        modeStopCatalogs = emptyList(),
    )

    @Test
    fun picker_startsASimulatedJourneyButNotLiveGps() {
        var startedId: String? = null
        composeRule.setContent {
            HslNavTheme {
                StartJourneyScreen(simulatedJourneys, onClose = {}, onStartSimulatedJourney = { startedId = it })
            }
        }

        composeRule.onNodeWithText("Real transit journeys start on Explore").performScrollTo().assertHasNoClickAction()
        composeRule.onNodeWithText(ferryJourney.title).performScrollTo().performClick()
        assertEquals(ferryJourney.id, startedId)
    }

    @Test
    fun review_needsAtLeastOneKeptStop() {
        composeRule.setContent {
            var deselected by remember { mutableStateOf(emptySet<String>()) }
            HslNavTheme {
                JourneyReviewScreen(
                    uiState = JourneyUiState(
                        simulatedJourney = ferryJourney,
                        isFinished = true,
                        deselectedStopIds = deselected,
                    ),
                    onStopKeptChange = { stopId, isKept ->
                        deselected = if (isKept) deselected - stopId else deselected + stopId
                    },
                    onAccept = {},
                    onDiscard = {},
                )
            }
        }

        val stop = composeRule.onNode(hasText("Kauppatori") and isToggleable())
        stop.assertHeightIsAtLeast(48.dp).assertIsOn()
        composeRule.onNodeWithText("Accept journey").assertIsEnabled()

        stop.performClick().assertIsOff()
        composeRule.onNodeWithText("Accept journey").assertIsNotEnabled()
        composeRule.onNodeWithText("Keep at least one stop to accept this journey.").assertExists()
    }

    @Test
    fun reveal_tapShowsTheFullRewardsImmediately() {
        showReveal(reducedMotion = false)
        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertDoesNotExist()

        composeRule.onNodeWithText("Journey complete!").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertExists()
    }

    @Test
    fun reveal_skipButtonShowsFullRewardsAndHidesOnceFinished() {
        showReveal(reducedMotion = false)
        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertDoesNotExist()

        composeRule.onNodeWithText("Skip animation").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertExists()
        composeRule.onNodeWithText("Skip animation").assertDoesNotExist()
    }

    @Test
    fun reveal_withReducedMotionShowsTheFullRewardsWithoutATap() {
        showReveal(reducedMotion = true)

        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertExists()
    }

    @Test
    fun reveal_showsDroppedRideNotesWhenProvided() {
        composeRule.setContent {
            HslNavTheme {
                JourneyRevealScreen(
                    journey = journey,
                    rewards = rewards,
                    onBackToMap = {},
                    reducedMotion = true,
                    droppedRideNotes = listOf("Bus 550 · Offline stretch could not be confirmed"),
                )
            }
        }

        composeRule.onNodeWithText("Not everything counted").performScrollTo().assertExists()
        composeRule.onNodeWithText(
            "• Bus 550 · Offline stretch could not be confirmed",
        ).performScrollTo().assertExists()
    }

    /** Stops the clock after the first frame, before the reveal has had time to play. */
    private fun showReveal(reducedMotion: Boolean) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            HslNavTheme {
                JourneyRevealScreen(journey, rewards, onBackToMap = {}, reducedMotion = reducedMotion)
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
    }
}
