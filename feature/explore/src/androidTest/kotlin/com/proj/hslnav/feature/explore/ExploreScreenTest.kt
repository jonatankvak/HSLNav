package com.proj.hslnav.feature.explore

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.designsystem.HslNavBottomBar
import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun primaryButton_heldPressAndReleaseSettlesWithoutInvalidPadding() {
        var clicked = false
        composeRule.setContent {
            HslNavTheme {
                HslNavPrimaryButton(text = "Start journey", onClick = { clicked = true })
            }
        }
        val button = composeRule.onNodeWithText("Start journey")
        composeRule.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(500)
        button.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.mainClock.autoAdvance = true
        button.assertHeightIsAtLeast(48.dp)
        assertTrue(clicked)
    }

    @Test
    fun compactBottomBar_showsFullJourneysLabel() {
        composeRule.setContent {
            HslNavTheme {
                HslNavBottomBar(
                    selectedTab = HslNavBottomTab.Journeys,
                    onSelectTab = {},
                    modifier = Modifier.width(320.dp),
                )
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Journeys", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val label = layouts.single()
        assertTrue("Journeys label clipped at ${label.size}", !label.isLineEllipsized(0))
    }

    @Test
    fun populatedState_rendersHierarchyAndTriggersStartJourney() {
        var startedJourney = false
        var recentered = false
        var selectedFilter: TransitMode? = null

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        nearbyTransitState = NearbyTransitUiState.Content(listOf(sampleStop())),
                    ),
                    onSelectModeFilter = { selectedFilter = it },
                    onSelectStop = {},
                    onRecenterMap = { recentered = true },
                    onRetry = {},
                    onStartJourney = { startedJourney = true },
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.TerritoryPill).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.LevelPill).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.NearbySheet).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.ProgressChallengeCard).assertIsDisplayed()
        composeRule.onNodeWithText("Network explored").assertIsDisplayed()
        composeRule.onNodeWithText("Suggested challenge", substring = true).assertIsDisplayed()

        // Verify >= 48dp accessible touch targets on key controls
        composeRule.onNodeWithTag(ExploreTestTags.StartJourneyButton)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(startedJourney)

        composeRule.onNodeWithTag(ExploreTestTags.RecenterButton)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertTrue(recentered)

        val tramChip = composeRule.onNodeWithTag(ExploreTestTags.modeChip(TransitMode.TRAM))
        tramChip.assertIsDisplayed()
        val touchHeightDp = with(composeRule.density) {
            tramChip.fetchSemanticsNode().touchBoundsInRoot.height.toDp()
        }
        assertTrue("Expected >= 48dp touch height, got $touchHeightDp", touchHeightDp >= 48.dp)
        tramChip.performClick()
        assertEquals(TransitMode.TRAM, selectedFilter)
    }

    @Test
    fun loadingState_showsLoadingBannerWhileKeepingControlsUsable() {
        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(nearbyTransitState = NearbyTransitUiState.Loading),
                    onSelectModeFilter = {},
                    onSelectStop = {},
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.LoadingBanner).assertIsDisplayed()
        composeRule.onNodeWithText("Loading nearby stops…").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.StartJourneyButton).assertIsDisplayed()
    }

    @Test
    fun compactErrorState_keepsRetryClearOfMapActions() {
        var retried = false

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        isExploringRemotely = true,
                        nearbyTransitState = NearbyTransitUiState.Error(
                            reason = NearbyTransitUiError.RATE_LIMITED,
                            retryable = true,
                            retryAfterSeconds = 15,
                        ),
                    ),
                    onSelectModeFilter = {},
                    onSelectStop = {},
                    onRecenterMap = {},
                    modifier = Modifier.height(600.dp),
                    onRetry = { retried = true },
                    onStartJourney = {},
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.ErrorCard).assertIsDisplayed()
        val error = composeRule.onNodeWithTag(ExploreTestTags.ErrorCard).fetchSemanticsNode()
        val recenter = composeRule.onNodeWithTag(ExploreTestTags.RecenterButton).fetchSemanticsNode()
        assertTrue(error.boundsInRoot.bottom <= recenter.boundsInRoot.top)
        composeRule.onNodeWithTag(ExploreTestTags.StartJourneyButton).assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Too many requests").assertIsDisplayed()
        composeRule.onNodeWithText("Digitransit rate limit reached. Try again in 15s.").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RetryButton)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(retried)
    }

    @Test
    fun emptyState_showsEmptyCardAndTriggersRetry() {
        var retried = false

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(nearbyTransitState = NearbyTransitUiState.Empty),
                    onSelectModeFilter = {},
                    onSelectStop = {},
                    onRecenterMap = {},
                    onRetry = { retried = true },
                    onStartJourney = {},
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.EmptyCard).assertIsDisplayed()
        composeRule.onNodeWithText("No nearby stops found").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RetryButton).performClick()
        assertTrue(retried)
    }

    @Test
    fun filteredEmptyState_clearsFilterWhenShowAllClicked() {
        var clearedTo: TransitMode? = TransitMode.FERRY

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        nearbyTransitState = NearbyTransitUiState.Content(listOf(sampleStop())),
                        selectedModeFilter = TransitMode.FERRY,
                    ),
                    onSelectModeFilter = { clearedTo = it },
                    onSelectStop = {},
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.FilteredEmptyCard).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.ClearFilterButton).performClick()
        assertNull(clearedTo)
    }

    @Test
    fun selectedStopCard_displaysStopDetailsAndDismisses() {
        var dismissedTo: String? = "initial"
        val stop = sampleStop()

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        nearbyTransitState = NearbyTransitUiState.Content(listOf(stop)),
                        selectedStopId = stop.location.id,
                    ),
                    onSelectModeFilter = {},
                    onSelectStop = { dismissedTo = it },
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.SelectedStopCard).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Dismiss stop details").performClick()
        assertNull(dismissedTo)
    }

    @Test
    fun remoteExploreState_displaysSubtleRemoteIndicatorAndNearbyRowSelection() {
        var selectedStopId: String? = null
        val stop = sampleStop()

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        nearbyTransitState = NearbyTransitUiState.Content(
                            items = listOf(stop),
                            isOfflineFallback = true,
                        ),
                        isExploringRemotely = true,
                    ),
                    onSelectModeFilter = {},
                    onSelectStop = { selectedStopId = it },
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.RemoteExploreBanner).assertIsDisplayed()
        composeRule.onNodeWithText("Exploring Helsinki remotely").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.nearbyStopRow(stop.location.id))
            .assertIsDisplayed()
            .performClick()
        assertEquals(stop.location.id, selectedStopId)
    }

    private fun sampleStop(): NearbyTransitItem = NearbyTransitItem(
        location = TransitLocation(
            id = "HSL:1020601",
            name = "Rautatientori",
            position = GeoPoint(latitude = 60.1712, longitude = 24.9414),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO, TransitMode.TRAM),
        ),
        walkingDistanceMeters = 120,
    )
}
