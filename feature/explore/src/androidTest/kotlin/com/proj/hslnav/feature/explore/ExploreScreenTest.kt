package com.proj.hslnav.feature.explore

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.designsystem.HslNavBottomBar
import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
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

    private var shownState by mutableStateOf(ExploreUiState())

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
    fun newPlayerState_rendersLevelOneZeroXpFirstChallengeAndAccessibleControls() {
        var startedJourney = false
        var recentered = false
        var selectedFilter: TransitMode? = null

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        nearbyTransitState = NearbyTransitUiState.Content(listOf(sampleStop())),
                        progress = ExploreProgressUiModel(
                            playerLevel = 1,
                            totalXp = 0,
                            xpIntoCurrentLevel = 0,
                            xpNeededForNextLevel = 50,
                            discoveredLocationsCount = 0,
                            trackedNetworkDiscoveredCount = 0,
                            trackedNetworkTotalCount = 106,
                            territoryDiscoveredCount = 0,
                            territoryClaimCount = 8,
                            activeChallenge = ExploreSuggestedChallengeUiModel(
                                id = "challenge-first-journey",
                                title = "Take your first journey",
                                description = "Ride any HSL vehicle to begin your map.",
                                currentCount = 0,
                                targetCount = 1,
                                xpReward = 20,
                            ),
                        ),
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
        composeRule.onNodeWithText("LV 1 · 0 XP", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("0 / 8").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.NearbySheet).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.ProgressChallengeCard).assertIsDisplayed()
        composeRule.onNodeWithText("Network explored").assertIsDisplayed()
        composeRule.onNodeWithText("0 / 106 stops").assertIsDisplayed()
        composeRule.onNodeWithText("Suggested challenge", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Take your first journey").assertIsDisplayed()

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
    fun populatedProgressionState_rendersLiveLevelXpAndDiscoveredStopBadge() {
        val stop = sampleStop()

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        nearbyTransitState = NearbyTransitUiState.Content(listOf(stop)),
                        discoveredLocationIds = setOf(stop.location.id),
                        selectedStopId = stop.location.id,
                        progress = ExploreProgressUiModel(
                            playerLevel = 3,
                            totalXp = 175,
                            xpIntoCurrentLevel = 50,
                            xpNeededForNextLevel = 100,
                            discoveredLocationsCount = 6,
                            trackedNetworkDiscoveredCount = 6,
                            trackedNetworkTotalCount = 106,
                            territoryDiscoveredCount = 4,
                            territoryClaimCount = 8,
                            activeChallenge = ExploreSuggestedChallengeUiModel(
                                id = "challenge-discover-8",
                                title = "Discover 8 transit locations",
                                description = "Expand your personal map.",
                                currentCount = 6,
                                targetCount = 8,
                                xpReward = 40,
                            ),
                        ),
                    ),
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

        composeRule.onNodeWithText("LV 3 · 175 XP", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("4 / 8").assertIsDisplayed()
        composeRule.onNodeWithText("6 / 106 stops").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.SelectedStopCard).assertIsDisplayed()
        composeRule.onNodeWithText("Discovered").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.nearbyStopRow(stop.location.id))
            .assert(isSelected() and hasClickAction())
    }

    @Test
    fun allChallengesCompletedState_rendersGracefulCompletedFallbackCard() {
        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        nearbyTransitState = NearbyTransitUiState.Content(listOf(sampleStop())),
                        progress = ExploreProgressUiModel(
                            playerLevel = 5,
                            totalXp = 410,
                            xpIntoCurrentLevel = 60,
                            xpNeededForNextLevel = 150,
                            discoveredLocationsCount = 15,
                            trackedNetworkDiscoveredCount = 15,
                            trackedNetworkTotalCount = 106,
                            territoryDiscoveredCount = 8,
                            territoryClaimCount = 8,
                            activeChallenge = null,
                            hasCompletedAllChallenges = true,
                        ),
                    ),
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

        composeRule.onNodeWithTag(ExploreTestTags.ProgressChallengeCard).assertIsDisplayed()
        composeRule.onNodeWithText("All challenges complete").assertIsDisplayed()
        composeRule.onNodeWithText("Helsinki network explorer").assertIsDisplayed()
    }

    @Test
    fun loadingState_isExplainedInSheetWhileKeepingControlsUsable() {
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

        assertStatusFillsNearbySheet(ExploreTestTags.LoadingStatus)
        composeRule.onNodeWithText("Loading nearby stops…").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.StartJourneyButton).assertIsDisplayed()
    }

    @Test
    fun compactErrorState_isExplainedInSheetWithRetry() {
        var retried = false

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        locationState = LocationState.PermissionRequired,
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

        assertStatusFillsNearbySheet(ExploreTestTags.ErrorStatus)
        composeRule.onNodeWithTag(ExploreTestTags.StartJourneyButton).assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Too many requests").assertIsDisplayed()
        composeRule.onNodeWithText("Digitransit rate limit reached. Try again in 15s.").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RetryButton)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(retried)
    }

    @Test
    fun emptyState_isExplainedInSheetAndTriggersRetry() {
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

        assertStatusFillsNearbySheet(ExploreTestTags.EmptyStatus)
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

        assertStatusFillsNearbySheet(ExploreTestTags.FilteredEmptyStatus)
        composeRule.onNodeWithTag(ExploreTestTags.ClearFilterButton).performClick()
        assertNull(clearedTo)
    }

    @Test
    fun hiddenSheet_movesEmptyStatusToMap() {
        setExploreScreen(ExploreUiState(nearbyTransitState = NearbyTransitUiState.Empty))
        composeRule.onNodeWithTag(ExploreTestTags.NearbyStatusCard).assertDoesNotExist()

        composeRule.onNodeWithTag(ExploreTestTags.NearbySheet).performTouchInput { swipeDown() }

        composeRule.onNodeWithTag(ExploreTestTags.NearbyStatusCard).assertIsDisplayed()
    }

    @Test
    fun largestText_keepsRetryAboveBottomBar() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                HslNavTheme {
                    ExploreScreen(
                        uiState = ExploreUiState(nearbyTransitState = NearbyTransitUiState.Empty),
                        onSelectModeFilter = {},
                        onSelectStop = {},
                        onRecenterMap = {},
                        modifier = Modifier.width(360.dp),
                        onRetry = {},
                        onStartJourney = {},
                    ) {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        val retry = composeRule.onNodeWithTag(ExploreTestTags.RetryButton).getUnclippedBoundsInRoot()
        val screen = composeRule.onNodeWithTag(ExploreTestTags.Root).getUnclippedBoundsInRoot()
        assertTrue("Retry $retry is cut off by $screen", retry.bottom <= screen.bottom)
    }

    @Test
    fun expandedSheet_settlesAtPeekWhenFilterLeavesNoStops() {
        val stops = List(8) { index ->
            sampleStop().let { it.copy(location = it.location.copy(id = "HSL:$index")) }
        }
        var uiState by mutableStateOf(ExploreUiState(nearbyTransitState = NearbyTransitUiState.Content(stops)))
        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = uiState,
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
        composeRule.onNodeWithTag(ExploreTestTags.NearbySheetToggle).performClick()
        composeRule.onNodeWithText("Less").assertIsDisplayed()

        uiState = ExploreUiState(
            nearbyTransitState = NearbyTransitUiState.Content(stops),
            selectedModeFilter = TransitMode.FERRY,
        )

        assertStatusFillsNearbySheet(ExploreTestTags.FilteredEmptyStatus)
        composeRule.onNodeWithTag(ExploreTestTags.StartJourneyButton).assertIsDisplayed()
    }

    @Test
    fun nearerStopsLoadedAtTopOfList_areShownFirst() {
        val stops = numberedStops()
        setExploreScreen(ExploreUiState(nearbyTransitState = NearbyTransitUiState.Content(stops.drop(5))))
        nearbyRow(stops[5]).assertIsDisplayed()

        shownState = ExploreUiState(nearbyTransitState = NearbyTransitUiState.Content(stops))

        nearbyRow(stops[0]).assertIsDisplayed()
    }

    @Test
    fun nearerStopsLoadedWhileScrolled_keepThePlayersPlace() {
        val stops = numberedStops()
        setExploreScreen(ExploreUiState(nearbyTransitState = NearbyTransitUiState.Content(stops.drop(5))))
        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(4)
        nearbyRow(stops[9]).assertIsDisplayed()

        shownState = ExploreUiState(nearbyTransitState = NearbyTransitUiState.Content(stops))

        nearbyRow(stops[9]).assertIsDisplayed()
        nearbyRow(stops[0]).assertDoesNotExist()
    }

    @Test
    fun singleStop_sheetStillReachesBottom() {
        setExploreScreen(ExploreUiState(nearbyTransitState = NearbyTransitUiState.Content(listOf(sampleStop()))))

        assertNearbySheetReachesBottom()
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
    fun cityPreviewState_displaysSubtleCityPreviewIndicatorAndNearbyRowSelection() {
        var selectedStopId: String? = null
        var retried = false
        var openedProfile = false
        val stop = sampleStop()

        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        nearbyTransitState = NearbyTransitUiState.Content(
                            items = listOf(stop),
                            isOfflineFallback = true,
                        ),
                    ),
                    onSelectModeFilter = {},
                    onSelectStop = { selectedStopId = it },
                    onRecenterMap = {},
                    onRetry = { retried = true },
                    onStartJourney = {},
                    onOpenProfile = { openedProfile = true },
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.CityPreviewBanner).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.OfflineFallbackBanner)
            .assertIsDisplayed()
            .performClick()
        assertTrue(retried)
        composeRule.onNodeWithTag(ExploreTestTags.LevelPill)
            .assertIsDisplayed()
            .performClick()
        assertTrue(openedProfile)
        composeRule.onNodeWithTag(ExploreTestTags.nearbyStopRow(stop.location.id))
            .assertIsDisplayed()
            .performClick()
        assertEquals(stop.location.id, selectedStopId)
    }

    @Test
    fun permissionRequired_offersAllowLocation() {
        var allowClicked = false
        setCityPreview(LocationState.PermissionRequired, onAllowLocation = { allowClicked = true })

        composeRule.onNodeWithText("Allow location").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.CityPreviewBanner).assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(allowClicked)
    }

    @Test
    fun providerDisabled_offersTurnOnLocation() {
        var turnOnClicked = false
        setCityPreview(LocationState.ProviderDisabled, onTurnOnLocation = { turnOnClicked = true })

        composeRule.onNodeWithText("Location unavailable").assertIsDisplayed()
        composeRule.onNodeWithText("Turn on location").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.CityPreviewBanner).assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(turnOnClicked)
    }

    @Test
    fun locating_showsProgressWithoutAction() {
        setCityPreview(LocationState.Locating)

        composeRule.onNodeWithText("City preview · Finding you…").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.CityPreviewBanner).assertHasNoClickAction()
    }

    @Test
    fun fixOutsideHsl_explainsCityPreviewWithoutAction() {
        setCityPreview(fixAt(HelsinkiTestCoordinates.OutsideHslServiceArea))

        composeRule.onNodeWithText("City preview · Outside HSL area").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.CityPreviewBanner).assertHasNoClickAction()
    }

    @Test
    fun fixInsideHsl_hidesCityPreviewPill() {
        setExploreScreen(
            ExploreUiState(
                userPosition = HelsinkiTestCoordinates.Kallio,
                locationState = fixAt(HelsinkiTestCoordinates.Kallio),
            ),
        )

        composeRule.onNodeWithTag(ExploreTestTags.CityPreviewBanner).assertDoesNotExist()
    }

    private fun assertStatusFillsNearbySheet(statusTag: String) {
        composeRule.onNodeWithTag(ExploreTestTags.NearbyStatusCard).assertDoesNotExist()
        assertNearbySheetReachesBottom()
        val status = composeRule.onNodeWithTag(statusTag).assertIsDisplayed().getUnclippedBoundsInRoot()
        val screen = composeRule.onNodeWithTag(ExploreTestTags.Root).getUnclippedBoundsInRoot()
        assertTrue("Status $status is cut off by $screen", status.bottom <= screen.bottom)
    }

    private fun assertNearbySheetReachesBottom() {
        val sheet = composeRule.onNodeWithTag(ExploreTestTags.NearbySheet).getUnclippedBoundsInRoot()
        val screen = composeRule.onNodeWithTag(ExploreTestTags.Root).getUnclippedBoundsInRoot()
        assertTrue("Sheet $sheet leaves a gap in $screen", sheet.bottom >= screen.bottom - 1.dp)
    }

    private fun setCityPreview(
        locationState: LocationState,
        onAllowLocation: () -> Unit = {},
        onTurnOnLocation: () -> Unit = {},
    ) = setExploreScreen(
        ExploreUiState(locationState = locationState),
        onAllowLocation,
        onTurnOnLocation,
    )

    private fun setExploreScreen(
        uiState: ExploreUiState,
        onAllowLocation: () -> Unit = {},
        onTurnOnLocation: () -> Unit = {},
    ) {
        shownState = uiState
        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = shownState,
                    onSelectModeFilter = {},
                    onSelectStop = {},
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                    onAllowLocation = onAllowLocation,
                    onTurnOnLocation = onTurnOnLocation,
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    private fun fixAt(position: GeoPoint) =
        LocationState.Fix(position = position, accuracyMeters = 5f, timestampMillis = 1_000L)

    private fun nearbyRow(stop: NearbyTransitItem) =
        composeRule.onNodeWithTag(ExploreTestTags.nearbyStopRow(stop.location.id))

    private fun numberedStops(): List<NearbyTransitItem> = List(20) { index ->
        sampleStop().let {
            it.copy(
                location = it.location.copy(id = "HSL:$index", name = "Stop $index"),
                walkingDistanceMeters = 50 * (index + 1),
            )
        }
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
