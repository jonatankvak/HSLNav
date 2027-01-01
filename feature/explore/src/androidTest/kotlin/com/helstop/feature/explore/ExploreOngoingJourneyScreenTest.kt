package com.helstop.feature.explore

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.designsystem.HelStopTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The app shell shows the **Ongoing Journey** itself, below Explore. */
@RunWith(AndroidJUnit4::class)
class ExploreOngoingJourneyScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ongoingJourney_leavesOnlyTheMapThatCanBeRecentered() {
        val events = mutableListOf<ExploreEvent>()
        val journey = OngoingJourney("live-1", startedAtEpochMillis = 1_000L, OngoingJourneyPhase.Tracking())
        composeRule.setContent {
            HelStopTheme {
                ExploreScreen(
                    uiState = ExploreUiState(ongoingJourney = journey),
                    onEvent = events::add,
                    mapContent = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.StartJourneyButton).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.ModeFilterRow).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.RecenterButton).assertIsDisplayed().performClick()
        assertEquals(listOf(ExploreEvent.RecenterMap), events)
    }

    @Test
    fun ongoingJourney_coversNothingAtTheBottomOfTheMap() {
        val journey = OngoingJourney("live-1", startedAtEpochMillis = 1_000L, OngoingJourneyPhase.Tracking())
        var uiState by mutableStateOf(ExploreUiState())
        var coveredBottom = 0.dp
        composeRule.setContent {
            HelStopTheme {
                ExploreScreen(
                    uiState = uiState,
                    onEvent = {},
                    mapContent = { _, coveredEdges -> coveredBottom = coveredEdges.calculateBottomPadding() },
                )
            }
        }
        composeRule.runOnIdle { assertTrue("The panel covers the map", coveredBottom > 0.dp) }

        uiState = ExploreUiState(ongoingJourney = journey)

        composeRule.runOnIdle { assertEquals(0.dp, coveredBottom) }
    }
}
