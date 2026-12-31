package com.proj.hslnav.feature.journey

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.testing.fixtures.sampleHelsinkiTerritories
import com.proj.hslnav.core.testing.fixtures.sampleMetroJourney
import org.junit.Rule
import org.junit.Test

class JourneyRevealScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val journey = sampleMetroJourney()
    private val rewards = ProgressionEngine.summarizeJourneyRewards(
        priorJourneys = emptyList(),
        acceptedJourney = journey,
        territories = sampleHelsinkiTerritories(),
        modeStopCatalogs = emptyList(),
    )

    @Test
    fun tapShowsTheFullRewardsImmediately() {
        showReveal(reducedMotion = false)
        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertDoesNotExist()

        composeRule.onNodeWithText("Journey complete!").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertExists()
    }

    @Test
    fun skipButtonShowsFullRewardsAndHidesOnceFinished() {
        showReveal(reducedMotion = false)
        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertDoesNotExist()

        composeRule.onNodeWithText("Skip animation").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertExists()
        composeRule.onNodeWithText("Skip animation").assertDoesNotExist()
    }

    @Test
    fun withReducedMotionShowsTheFullRewardsWithoutATap() {
        showReveal(reducedMotion = true)

        composeRule.onNodeWithText("+${rewards.totalXpEarned} XP").assertExists()
    }

    @Test
    fun aStopVisitedTwiceIsDrawnOnce() {
        val again = journey.visitedStops.first().copy(visitedAtEpochMillis = journey.finishedAtEpochMillis)
        val revisiting = journey.copy(visitedStops = journey.visitedStops + again)
        composeRule.setContent {
            HslNavTheme {
                JourneyRevealScreen(revisiting, rewards, onBackToMap = {}, reducedMotion = false)
            }
        }

        composeRule.onNodeWithContentDescription("Journey path with 2 places").assertExists()
    }

    @Test
    fun showsDroppedRideNotesWhenProvided() {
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
