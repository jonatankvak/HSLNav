package com.helstop.feature.explore

import com.helstop.core.data.nearby.NearbyTransitFailure
import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.maps.TerritoryOverlayStatus
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.JourneySource
import com.helstop.core.model.JourneyVisitedStop
import com.helstop.core.model.ModeStopCatalog
import com.helstop.core.model.ModeStopCatalogSource
import com.helstop.core.model.NearbyTransitData
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.TerritoryProgress
import com.helstop.core.model.TrackedMode
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.testing.fakes.FakeLocationRepository
import com.helstop.core.testing.fakes.FakeNearbyTransitRepository
import com.helstop.core.testing.fakes.FakeProgressionRepository
import com.helstop.core.testing.fakes.FakeTerritoryRepository
import com.helstop.core.testing.fixtures.HelsinkiTestCoordinates
import com.helstop.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.helstop.core.testing.fixtures.sampleKallioTerritory
import com.helstop.core.testing.fixtures.sampleTerritory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_loadsNearbyTransitAndTerritories() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val territories = listOf(sampleTerritory(), sampleKallioTerritory())
        val territoryRepo = FakeTerritoryRepository(territories)
        val progressionRepo = FakeProgressionRepository(
            initialProgression = ProgressionEngine.derive(
                journeys = emptyList(),
                territories = territories,
                modeStopCatalogs = sampleCatalogs(),
            ),
        )

        val viewModel = createExploreViewModel(
            nearbyTransitRepository = repository,
            territoryRepository = territoryRepo,
            progressionRepository = progressionRepo,
        )

        // The bundled territories are read in the background, so the very first state has none.
        assertEquals(NearbyTransitUiState.Loading, viewModel.uiState.value.nearbyTransitState)
        assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritory.name)
        assertTrue(viewModel.uiState.value.territories.isEmpty())
        assertEquals(1, viewModel.uiState.value.progression.level.level)
        assertEquals(0, viewModel.uiState.value.progression.totalXp)

        collectUiStates(viewModel)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.nearbyTransitState is NearbyTransitUiState.Content)
        assertEquals(2, state.stops.nearby.size)
        assertEquals(2, state.stops.mapItems.size)
        assertTrue(state.stops.mapItems.none { it.discovered })
        assertEquals(2, state.territories.size)
        assertTrue(state.territories.all { it.status == TerritoryOverlayStatus.UNCLAIMED })
        assertEquals(1, state.progression.level.level)
        assertEquals(0, state.progression.totalXp)
        assertEquals(0, state.progression.discoveredLocationCount)
        assertEquals(0, state.progression.trackedNetworkDiscoveredCount)
        assertEquals(4, state.progression.trackedNetworkTotalCount)
        assertEquals("Take your first journey", state.progression.activeSuggestedChallenge?.title)
        assertFalse(repository.forceRefreshCalls.single())
    }

    @Test
    fun deviceLocationUpdatedBeforeFirstProgressionEmission_updatesAnchorThenAppliesProgression() =
        runTest(testDispatcher) {
            val kallioPoint = HelsinkiTestCoordinates.Kallio
            val territories =
                listOf(sampleTerritory(targetDiscoveryCount = 1, claimDiscoveryCount = 2), sampleKallioTerritory())
            val territoryRepo = FakeTerritoryRepository(territories)
            val repository = FakeNearbyTransitRepository(
                queuedResponses = listOf(
                    Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
                    Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
                ),
            )
            val delayedProgressionRepo = DelayedProgressionRepository()
            val locationRepository = FakeLocationRepository()

            val viewModel = createExploreViewModel(
                nearbyTransitRepository = repository,
                territoryRepository = territoryRepo,
                progressionRepository = delayedProgressionRepo,
                locationRepository = locationRepository,
            )
            collectUiStates(viewModel)

            // Location update arrives before ProgressionRepository has emitted anything.
            locationRepository.setState(fixAt(kallioPoint))
            advanceUntilIdle()

            val preProgressionState = viewModel.uiState.value
            assertFalse(preProgressionState.isCityPreview)
            assertEquals("Kallio & Sörnäinen", preProgressionState.currentTerritory.name)
            assertEquals(0, preProgressionState.currentTerritory.discoveredCount)
            assertEquals(20, preProgressionState.currentTerritory.claimCount)
            assertEquals(2, preProgressionState.territories.size)
            assertTrue(preProgressionState.territories.all { it.status == TerritoryOverlayStatus.UNCLAIMED })

            // Now ProgressionRepository emits a Kallio discovery -> HUD & overlays update cleanly.
            delayedProgressionRepo.emit(
                ProgressionEngine.derive(
                    journeys = listOf(
                        Journey(
                            id = "j-kallio",
                            title = "Kallio stop",
                            source = JourneySource.LIVE_GPS,
                            startedAtEpochMillis = 1_000L,
                            finishedAtEpochMillis = 2_000L,
                            visitedStops = listOf(
                                JourneyVisitedStop(
                                    stopId = "HSL:1111111",
                                    stopName = "Hakaniemi",
                                    stopPosition = kallioPoint,
                                    stopKind = TransitLocationKind.STATION,
                                    modes = setOf(TransitMode.METRO),
                                    visitedAtEpochMillis = 1_500L,
                                ),
                            ),
                            path = emptyList(),
                        ),
                    ),
                    territories = territories,
                    modeStopCatalogs = sampleCatalogs(),
                ),
            )
            advanceUntilIdle()

            val postProgressionState = viewModel.uiState.value
            assertEquals("Kallio & Sörnäinen", postProgressionState.currentTerritory.name)
            assertEquals(1, postProgressionState.currentTerritory.discoveredCount)
            assertEquals(20, postProgressionState.currentTerritory.claimCount)
            assertEquals(
                TerritoryOverlayStatus.IN_PROGRESS,
                postProgressionState.territories.first { it.id == "kallio" }.status,
            )
        }

    @Test
    fun deviceLocationInsideHslServiceAreaOutsideTerritories_usesHslFallbackAndZeroTerritoryCounts() =
        runTest(testDispatcher) {
            // Inside HSL Service Area polygon (Kirkkonummi/western Espoo), outside central/kallio boxes.
            val insideHslOutsideTerritories = GeoPoint(latitude = 60.12, longitude = 24.45)
            val territories = listOf(sampleTerritory(), sampleKallioTerritory())
            val territoryRepo = FakeTerritoryRepository(territories)
            val repository = FakeNearbyTransitRepository(
                queuedResponses = listOf(
                    Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
                    Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
                ),
            )

            val locationRepository = FakeLocationRepository()
            val viewModel = createExploreViewModel(
                nearbyTransitRepository = repository,
                territoryRepository = territoryRepo,
                locationRepository = locationRepository,
            )
            collectUiStates(viewModel)
            advanceUntilIdle()

            locationRepository.setState(fixAt(insideHslOutsideTerritories))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isCityPreview)
            assertEquals(insideHslOutsideTerritories, state.userPosition)
            assertEquals(ExploreUiState.HslServiceAreaFallbackName, state.currentTerritory.name)
            assertEquals(0, state.currentTerritory.discoveredCount)
            assertEquals(0, state.currentTerritory.claimCount)
        }

    @Test
    fun progressionUpdates_driveHudDiscoveredStopsAndTerritoryOverlayStatuses() = runTest(testDispatcher) {
        val territories =
            listOf(sampleTerritory(targetDiscoveryCount = 1, claimDiscoveryCount = 2), sampleKallioTerritory())
        val territoryRepo = FakeTerritoryRepository(territories)
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val progressionRepo = FakeProgressionRepository(
            initialProgression = ProgressionEngine.derive(
                journeys = emptyList(),
                territories = territories,
                modeStopCatalogs = sampleCatalogs(),
            ),
        )

        val viewModel = createExploreViewModel(
            nearbyTransitRepository = repository,
            territoryRepository = territoryRepo,
            progressionRepository = progressionRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.progression.discoveredLocationCount)
        assertTrue(viewModel.uiState.value.territories.all { it.status == TerritoryOverlayStatus.UNCLAIMED })

        val journeyWithClaimAndInProgress = Journey(
            id = "j-1",
            title = "Central & Kallio",
            source = JourneySource.LIVE_GPS,
            startedAtEpochMillis = 1_000L,
            finishedAtEpochMillis = 2_000L,
            visitedStops = listOf(
                JourneyVisitedStop(
                    stopId = "HSL:1020601",
                    stopName = "Rautatientori platform 1",
                    stopPosition = GeoPoint(60.1712, 24.9414),
                    stopKind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.METRO),
                    visitedAtEpochMillis = 1_100L,
                    parentStationId = "HSL:1000103",
                    parentStationName = "Rautatientori",
                    parentStationPosition = GeoPoint(60.1712, 24.9414),
                ),
                JourneyVisitedStop(
                    stopId = "HSL:1020444",
                    stopName = "Lasipalatsi",
                    stopPosition = GeoPoint(60.1704, 24.9369),
                    stopKind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.TRAM),
                    visitedAtEpochMillis = 1_300L,
                ),
                JourneyVisitedStop(
                    stopId = "HSL:1111111",
                    stopName = "Hakaniemi",
                    stopPosition = GeoPoint(60.1840, 24.9500),
                    stopKind = TransitLocationKind.STATION,
                    modes = setOf(TransitMode.METRO),
                    visitedAtEpochMillis = 1_600L,
                ),
            ),
            path = listOf(
                JourneyPathPoint(GeoPoint(60.1712, 24.9414), 1_000L),
                JourneyPathPoint(GeoPoint(60.1840, 24.9500), 2_000L),
            ),
        )

        progressionRepo.setProgression(
            ProgressionEngine.derive(
                journeys = listOf(journeyWithClaimAndInProgress),
                territories = territories,
                modeStopCatalogs = sampleCatalogs(),
            ),
        )
        advanceUntilIdle()

        val updated = viewModel.uiState.value
        assertEquals(3, updated.progression.discoveredLocationCount)
        assertTrue(updated.progression.totalXp > 0)
        assertTrue(updated.progression.level.level >= 2)
        assertEquals(2, updated.currentTerritory.discoveredCount)
        assertEquals(2, updated.currentTerritory.claimCount)
        assertEquals(
            TerritoryOverlayStatus.CLAIMED,
            updated.territories.first { it.id == "central" }.status,
        )
        assertEquals(
            TerritoryOverlayStatus.IN_PROGRESS,
            updated.territories.first { it.id == "kallio" }.status,
        )
        assertTrue(updated.stops.mapItems.all { it.discovered })
    }

    @Test
    fun modeFilter_filtersStopsAndClearsHiddenSelection() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val viewModel = createExploreViewModel(repository)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.onAction(ExploreEvent.SelectStop("HSL:1000103"))
        advanceUntilIdle()
        assertEquals("HSL:1000103", viewModel.uiState.value.selectedStopId)

        viewModel.onAction(ExploreEvent.SelectModeFilter(TransitMode.METRO))
        advanceUntilIdle()
        assertEquals("HSL:1000103", viewModel.uiState.value.selectedStopId)

        viewModel.onAction(ExploreEvent.SelectModeFilter(TransitMode.TRAM))
        advanceUntilIdle()
        assertEquals(TransitMode.TRAM, viewModel.uiState.value.selectedModeFilter)
        assertEquals(1, viewModel.uiState.value.stops.nearby.size)
        assertEquals("HSL:1020444", viewModel.uiState.value.stops.nearby.single().item.location.id)
        assertNull(viewModel.uiState.value.selectedStopId)

        // Selecting a mode with no matching stops leaves nothing to list
        viewModel.onAction(ExploreEvent.SelectModeFilter(TransitMode.FERRY))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Content)
        assertTrue(viewModel.uiState.value.stops.nearby.isEmpty())
        assertTrue(viewModel.uiState.value.stops.mapItems.isEmpty())

        // Tapping the active mode again clears the filter back to All
        viewModel.onAction(ExploreEvent.SelectModeFilter(TransitMode.FERRY))
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.selectedModeFilter)
        assertEquals(2, viewModel.uiState.value.stops.nearby.size)
    }

    @Test
    fun retryFromOfflineFallback_keepsVisibleStopsWhileRefreshing() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            queuedResponses = listOf(
                Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems(), isOfflineFallback = true)),
                Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems(), isOfflineFallback = false)),
            ),
        )
        val viewModel = createExploreViewModel(repository)
        val states = collectUiStates(viewModel)
        advanceUntilIdle()
        assertEquals(StopsFreshness.OFFLINE, viewModel.uiState.value.freshness)
        states.clear()

        viewModel.onAction(ExploreEvent.Retry)
        advanceUntilIdle()

        assertTrue(states.all { it.nearbyTransitState is NearbyTransitUiState.Content })
        assertEquals(StopsFreshness.CURRENT, viewModel.uiState.value.freshness)
        assertEquals(listOf(false, true), repository.forceRefreshCalls)
    }

    @Test
    fun refreshThatDoesNotWork_keepsTheStopsAndSaysStillOffline() = runTest(testDispatcher) {
        val savedStops = Result.success(
            NearbyTransitData(sampleCentralHelsinkiNearbyItems(), isOfflineFallback = true),
        )
        val noConnection = Result.failure<NearbyTransitData>(NearbyTransitFailure.Connection(RuntimeException()))

        listOf(savedStops, noConnection).forEach { refreshed ->
            val viewModel = createExploreViewModel(
                FakeNearbyTransitRepository(queuedResponses = listOf(savedStops, refreshed)),
            )
            collectUiStates(viewModel)
            advanceUntilIdle()

            viewModel.onAction(ExploreEvent.Retry)
            advanceUntilIdle()

            assertEquals(StopsFreshness.STILL_OFFLINE, viewModel.uiState.value.freshness)
            assertEquals(2, viewModel.uiState.value.stops.nearby.size)
        }
    }

    @Test
    fun retry_forcesRefreshAndRecoversFromError() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            queuedResponses = listOf(
                Result.failure(NearbyTransitFailure.Connection(RuntimeException("offline"))),
                Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
            ),
        )
        val viewModel = createExploreViewModel(repository)
        collectUiStates(viewModel)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Error)

        viewModel.onAction(ExploreEvent.Retry)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Content)
        assertEquals(listOf(false, true), repository.forceRefreshCalls)
    }

    @Test
    fun loadFailure_blamesTheInternetOnlyWhenThatIsTheProblem() = runTest(testDispatcher) {
        val cause = IllegalStateException()
        val repository = FakeNearbyTransitRepository()
        val viewModel = createExploreViewModel(repository)
        collectUiStates(viewModel)

        mapOf(
            NearbyTransitFailure.Connection(cause) to true,
            NearbyTransitFailure.ServiceUnavailable(503, cause) to false,
            NearbyTransitFailure.Authorization(401, cause) to false,
            NearbyTransitFailure.RateLimited(30, cause) to false,
            cause to false,
        ).forEach { (failure, isInternetProblem) ->
            repository.setDefaultResponse(Result.failure(failure))
            viewModel.onAction(ExploreEvent.Retry)
            advanceUntilIdle()
            assertEquals(NearbyTransitUiState.Error(isInternetProblem), viewModel.uiState.value.nearbyTransitState)
        }
    }

    @Test
    fun territoryOverlay_isClaimedOnlyAtTheTerritoryClaimAndNotAtTheMilestone() = runTest(testDispatcher) {
        val territory = sampleTerritory(targetDiscoveryCount = 3, claimDiscoveryCount = 8)
        val progressionRepository = FakeProgressionRepository()
        val viewModel = createExploreViewModel(progressionRepository = progressionRepository)
        collectUiStates(viewModel)

        mapOf(
            0 to TerritoryOverlayStatus.UNCLAIMED,
            2 to TerritoryOverlayStatus.IN_PROGRESS,
            3 to TerritoryOverlayStatus.IN_PROGRESS,
            8 to TerritoryOverlayStatus.CLAIMED,
        ).forEach { (discoveredCount, expected) ->
            val progress = TerritoryProgress(
                territory = territory,
                discoveredLocationIds = (1..discoveredCount).map { "HSL:$it" }.toSet(),
                discoveredCount = discoveredCount,
                targetCount = 3,
                claimCount = 8,
            )
            progressionRepository.setProgression(NewPlayerProgression.copy(territoryProgress = listOf(progress)))
            advanceUntilIdle()
            assertEquals(expected, viewModel.uiState.value.territories.single().status)
        }
    }

    @Test
    fun currentTerritory_countsUpToTheTerritoryClaim() = runTest(testDispatcher) {
        val territory = sampleTerritory(targetDiscoveryCount = 3, claimDiscoveryCount = 8)
        val progress = TerritoryProgress(
            territory = territory,
            discoveredLocationIds = (1..9).map { "HSL:$it" }.toSet(),
            discoveredCount = 9,
            targetCount = 3,
            claimCount = 8,
        )
        val viewModel = createExploreViewModel(
            territoryRepository = FakeTerritoryRepository(listOf(territory)),
            progressionRepository = FakeProgressionRepository().apply {
                setProgression(NewPlayerProgression.copy(territoryProgress = listOf(progress)))
            },
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(
            ExploreCurrentTerritory(territory.name, discoveredCount = 8, milestoneCount = 3, claimCount = 8),
            viewModel.uiState.value.currentTerritory,
        )
    }

    @Test
    fun emptyResponse_setsEmptyState() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(emptyList())),
        )
        val viewModel = createExploreViewModel(repository)
        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(NearbyTransitUiState.Empty, viewModel.uiState.value.nearbyTransitState)
    }

    @Test
    fun selectionAndRecenterUpdates_reusePrecomputedFilteredAndMapItemLists() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val viewModel = createExploreViewModel(repository)
        collectUiStates(viewModel)
        advanceUntilIdle()

        val initialState = viewModel.uiState.value
        viewModel.onAction(ExploreEvent.SelectStop("HSL:1000103"))
        viewModel.onAction(ExploreEvent.RecenterMap)
        advanceUntilIdle()

        val updatedState = viewModel.uiState.value
        assertEquals("HSL:1000103", updatedState.selectedStopId)
        assertTrue(initialState.stops.nearby === updatedState.stops.nearby)
        assertTrue(initialState.stops.mapItems === updatedState.stops.mapItems)
    }

    @Test
    fun recenterMap_incrementsCounter() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(emptyList())),
        )
        val viewModel = createExploreViewModel(repository)
        collectUiStates(viewModel)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.recenterRequest)

        viewModel.onAction(ExploreEvent.RecenterMap)
        viewModel.onAction(ExploreEvent.RecenterMap)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.recenterRequest)
    }

    @Test
    fun deviceLocationUpdates_applyHslGeofenceAndPreserveLiveTerritoryStatuses() = runTest(testDispatcher) {
        val kallioPoint = HelsinkiTestCoordinates.Kallio
        val outsideHsl = HelsinkiTestCoordinates.OutsideHslServiceArea
        val territories =
            listOf(sampleTerritory(targetDiscoveryCount = 1, claimDiscoveryCount = 1), sampleKallioTerritory())
        val territoryRepo = FakeTerritoryRepository(territories)
        val repository = FakeNearbyTransitRepository(
            queuedResponses = listOf(
                Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
                Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
                Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
            ),
        )
        val claimedCentralProgression = ProgressionEngine.derive(
            journeys = listOf(
                Journey(
                    id = "j-central",
                    title = "Central stop",
                    source = JourneySource.LIVE_GPS,
                    startedAtEpochMillis = 1_000L,
                    finishedAtEpochMillis = 2_000L,
                    visitedStops = listOf(
                        JourneyVisitedStop(
                            stopId = "HSL:1020444",
                            stopName = "Lasipalatsi",
                            stopPosition = GeoPoint(60.1704, 24.9369),
                            stopKind = TransitLocationKind.STOP,
                            modes = setOf(TransitMode.TRAM),
                            visitedAtEpochMillis = 1_200L,
                        ),
                    ),
                    path = emptyList(),
                ),
            ),
            territories = territories,
            modeStopCatalogs = sampleCatalogs(),
        )
        val locationRepository = FakeLocationRepository()
        val viewModel = createExploreViewModel(
            nearbyTransitRepository = repository,
            territoryRepository = territoryRepo,
            progressionRepository = FakeProgressionRepository(initialProgression = claimedCentralProgression),
            locationRepository = locationRepository,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        // Default startup without device GPS fix anchors to Central Helsinki in City Preview.
        assertTrue(viewModel.uiState.value.isCityPreview)
        assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritory.name)
        assertEquals(1, viewModel.uiState.value.currentTerritory.discoveredCount)
        assertEquals(
            TerritoryOverlayStatus.CLAIMED,
            viewModel.uiState.value.territories.first { it.id == "central" }.status,
        )

        // Device inside HSL Service Area clears City Preview, updates current territory counts,
        // and preserves live CLAIMED status for Central Helsinki.
        locationRepository.setState(fixAt(kallioPoint))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isCityPreview)
        assertEquals(kallioPoint, viewModel.uiState.value.userPosition)
        assertEquals("Kallio & Sörnäinen", viewModel.uiState.value.currentTerritory.name)
        assertEquals(0, viewModel.uiState.value.currentTerritory.discoveredCount)
        assertEquals(20, viewModel.uiState.value.currentTerritory.claimCount)
        assertEquals(
            TerritoryOverlayStatus.CLAIMED,
            viewModel.uiState.value.territories.first { it.id == "central" }.status,
        )

        // Device outside HSL Service Area re-anchors to Central Helsinki in City Preview.
        locationRepository.setState(fixAt(outsideHsl))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isCityPreview)
        assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritory.name)
        assertEquals(1, viewModel.uiState.value.currentTerritory.discoveredCount)
        assertEquals(3, repository.forceRefreshCalls.size)
    }

    private fun sampleCatalogs(): List<ModeStopCatalog> = TrackedMode.entries.map { mode ->
        ModeStopCatalog(
            mode = mode,
            locations = listOf(
                TransitLocation(
                    id = "HSL:catalog-${mode.name}",
                    name = "${mode.name} stop",
                    position = GeoPoint(60.17, 24.94),
                    kind = TransitLocationKind.STOP,
                    modes = setOf(mode.transitMode),
                ),
            ),
            updatedAtEpochMillis = 0L,
            source = ModeStopCatalogSource.OFFLINE_FALLBACK,
        )
    }

    private class DelayedProgressionRepository : ProgressionRepository by FakeProgressionRepository() {
        private val flow = MutableSharedFlow<PlayerProgression>(replay = 1)

        suspend fun emit(progression: PlayerProgression) {
            flow.emit(progression)
        }

        override fun observeProgression(): Flow<PlayerProgression> = flow
    }
}

private val ExploreUiState.freshness: StopsFreshness?
    get() = (nearbyTransitState as? NearbyTransitUiState.Content)?.freshness
