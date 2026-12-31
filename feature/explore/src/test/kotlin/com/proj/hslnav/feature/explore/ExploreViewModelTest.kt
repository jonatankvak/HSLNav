package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.nearby.NearbyTransitFailure
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TerritoryProgress
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import com.proj.hslnav.core.testing.fakes.FakeModeStopCatalogRepository
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
import com.proj.hslnav.core.testing.fixtures.kamppiStation
import com.proj.hslnav.core.testing.fixtures.lasipalatsiStop
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.proj.hslnav.core.testing.fixtures.sampleKallioTerritory
import com.proj.hslnav.core.testing.fixtures.sampleNearbyTransitItem
import com.proj.hslnav.core.testing.fixtures.sampleTerritory
import com.proj.hslnav.core.testing.fixtures.sampleTransitLocation
import kotlinx.coroutines.CompletableDeferred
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
    fun init_loadsNearbyTransitTerritoriesAndTriggersNonBlockingCatalogRefresh() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val territories = listOf(sampleTerritory(), sampleKallioTerritory())
        val territoryRepo = FakeTerritoryRepository(territories)
        val catalogRepo = FakeModeStopCatalogRepository()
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
            modeStopCatalogRepository = catalogRepo,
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
        assertEquals(listOf(false), catalogRepo.refreshAllCalls)
    }

    @Test
    fun modeStopCatalogRefreshInFlight_doesNotBlockNearbyTransitOrProgression() = runTest(testDispatcher) {
        val refreshGate = CompletableDeferred<Result<List<ModeStopCatalog>>>()
        val territories = listOf(sampleTerritory())
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val catalogRepo = PendingRefreshCatalogRepository(refreshGate)
        val progressionRepo = FakeProgressionRepository(
            initialProgression = ProgressionEngine.derive(
                journeys = emptyList(),
                territories = territories,
                modeStopCatalogs = sampleCatalogs(),
            ),
        )

        val viewModel = createExploreViewModel(
            nearbyTransitRepository = repository,
            territoryRepository = FakeTerritoryRepository(territories),
            progressionRepository = progressionRepo,
            modeStopCatalogRepository = catalogRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        // Catalog sync is still suspended in flight, yet nearby stops and progression already rendered.
        assertEquals(listOf(false), catalogRepo.refreshAllCalls)
        assertFalse(refreshGate.isCompleted)
        val state = viewModel.uiState.value
        assertTrue(state.nearbyTransitState is NearbyTransitUiState.Content)
        assertEquals(2, state.stops.nearby.size)
        assertEquals(4, state.progression.trackedNetworkTotalCount)

        refreshGate.complete(Result.success(sampleCatalogs()))
        advanceUntilIdle()
        assertTrue(refreshGate.isCompleted)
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
    fun modeStopCatalogRefreshFailure_doesNotSurfaceErrorInUiState() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val catalogRepo = FakeModeStopCatalogRepository().apply {
            refreshFailure = IllegalStateException("offline")
        }

        val viewModel = createExploreViewModel(
            nearbyTransitRepository = repository,
            territoryRepository = FakeTerritoryRepository(),
            modeStopCatalogRepository = catalogRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(listOf(false), catalogRepo.refreshAllCalls)
        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Content)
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
        assertTrue(viewModel.uiState.value.isOfflineFallback)
        states.clear()

        viewModel.onAction(ExploreEvent.Retry)
        advanceUntilIdle()

        assertTrue(states.all { it.nearbyTransitState is NearbyTransitUiState.Content })
        assertFalse(viewModel.uiState.value.isOfflineFallback)
        assertEquals(listOf(false, true), repository.forceRefreshCalls)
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
    fun loadFailures_explainWhatHappenedAndWhetherRetryingHelps() = runTest(testDispatcher) {
        val cause = IllegalStateException()
        val notAuthorized = NearbyTransitUiState.Error(
            title = "Transit data unavailable",
            message = "Digitransit API key is missing or not authorized.",
            retryable = false,
        )
        val repository = FakeNearbyTransitRepository()
        val viewModel = createExploreViewModel(repository)
        collectUiStates(viewModel)

        mapOf(
            NearbyTransitFailure.InvalidQuery("radius") to NearbyTransitUiState.Error(
                title = "Invalid area query",
                message = "Unable to query stops for this location.",
                retryable = false,
            ),
            NearbyTransitFailure.Configuration(cause) to notAuthorized,
            NearbyTransitFailure.Authorization(401, cause) to notAuthorized,
            NearbyTransitFailure.RequestRejected(400, cause) to notAuthorized,
            NearbyTransitFailure.Connection(cause) to NearbyTransitUiState.Error(
                title = "Unable to load stops",
                message = "Check your internet connection and try again.",
                retryable = true,
            ),
            NearbyTransitFailure.RateLimited(30, cause) to NearbyTransitUiState.Error(
                title = "Too many requests",
                message = "Digitransit rate limit reached. Try again in 30s.",
                retryable = true,
            ),
            NearbyTransitFailure.RateLimited(null, cause) to NearbyTransitUiState.Error(
                title = "Too many requests",
                message = "Digitransit rate limit reached. Please try again shortly.",
                retryable = true,
            ),
            NearbyTransitFailure.InvalidResponse(cause) to NearbyTransitUiState.Error(
                title = "Unexpected transit data",
                message = "The transit service returned an unreadable response.",
                retryable = true,
            ),
            cause to NearbyTransitUiState.Error(
                title = "Could not load stops",
                message = "Something went wrong while fetching nearby stops.",
                retryable = true,
            ),
        ).forEach { (failure, expected) ->
            repository.setDefaultResponse(Result.failure(failure))
            viewModel.onAction(ExploreEvent.Retry)
            advanceUntilIdle()
            assertEquals(expected, viewModel.uiState.value.nearbyTransitState)
        }
    }

    @Test
    fun platforms_areGroupedIntoTheirStationBeforeFiltering() = runTest(testDispatcher) {
        fun platform(id: String, mode: TransitMode, distance: Int) = sampleNearbyTransitItem(
            location = sampleTransitLocation(id = id, modes = setOf(mode)),
            walkingDistanceMeters = distance,
            parentStation = kamppiStation(),
        )
        val items = listOf(
            sampleNearbyTransitItem(lasipalatsiStop(), walkingDistanceMeters = 210),
            platform("HSL:1040201", TransitMode.BUS, distance = 140),
            platform("HSL:1040202", TransitMode.TRAM, distance = 160),
        )
        val viewModel = createExploreViewModel(
            FakeNearbyTransitRepository(defaultResponse = Result.success(NearbyTransitData(items))),
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        val nearby = viewModel.uiState.value.stops.nearby.map { it.item.location }
        assertEquals(listOf(kamppiStation().id, lasipalatsiStop().id), nearby.map { it.id })
        assertEquals(setOf(TransitMode.METRO, TransitMode.BUS, TransitMode.TRAM), nearby.first().modes)

        viewModel.onAction(ExploreEvent.SelectModeFilter(TransitMode.METRO))
        advanceUntilIdle()
        assertEquals(
            listOf(kamppiStation().id),
            viewModel.uiState.value.stops.nearby.map { it.item.location.id },
        )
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

    private class DelayedProgressionRepository : ProgressionRepository {
        private val flow = MutableSharedFlow<PlayerProgression>(replay = 1)

        suspend fun emit(progression: PlayerProgression) {
            flow.emit(progression)
        }

        override fun observeProgression(): Flow<PlayerProgression> = flow

        override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> =
            error("Not used by ExploreViewModel")

        override suspend fun getCurrentProgression(): PlayerProgression =
            error("Not used by ExploreViewModel")

        override suspend fun summarizeJourneyRewards(journey: Journey): JourneyRewardSummary =
            error("Not used by ExploreViewModel")
    }

    private class PendingRefreshCatalogRepository(
        private val refreshGate: CompletableDeferred<Result<List<ModeStopCatalog>>>,
    ) : ModeStopCatalogRepository by FakeModeStopCatalogRepository() {
        val refreshAllCalls = mutableListOf<Boolean>()

        override suspend fun refreshAllModeStopCatalogs(forceRefresh: Boolean): Result<List<ModeStopCatalog>> {
            refreshAllCalls += forceRefresh
            return refreshGate.await()
        }
    }
}
