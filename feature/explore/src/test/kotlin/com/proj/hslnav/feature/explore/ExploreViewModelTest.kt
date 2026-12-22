package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.nearby.NearbyTransitFailure
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import com.proj.hslnav.core.testing.fakes.FakeModeStopCatalogRepository
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.proj.hslnav.core.testing.fixtures.sampleKallioTerritory
import com.proj.hslnav.core.testing.fixtures.sampleTerritory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

        val viewModel = createViewModel(
            repository = repository,
            territories = territoryRepo,
            progressionRepository = progressionRepo,
            modeStopCatalogRepository = catalogRepo,
        )

        // Before first coroutine emission, bundled territories are rendered UNCLAIMED (no empty flash).
        assertEquals(NearbyTransitUiState.Loading, viewModel.uiState.value.nearbyTransitState)
        assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritoryName)
        assertEquals(2, viewModel.uiState.value.territories.size)
        assertTrue(viewModel.uiState.value.territories.all { it.status == TerritoryOverlayStatus.UNCLAIMED })
        assertEquals(1, viewModel.uiState.value.progress.playerLevel)
        assertEquals(0, viewModel.uiState.value.progress.totalXp)

        subscribeUiState(viewModel)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.nearbyTransitState is NearbyTransitUiState.Content)
        assertEquals(2, state.filteredItems.size)
        assertEquals(2, state.mapItems.size)
        assertTrue(state.mapItems.none { it.discovered })
        assertEquals(1, state.progress.playerLevel)
        assertEquals(0, state.progress.totalXp)
        assertEquals(0, state.progress.discoveredLocationsCount)
        assertEquals(0, state.progress.trackedNetworkDiscoveredCount)
        assertEquals(4, state.progress.trackedNetworkTotalCount)
        assertEquals("Take your first journey", state.progress.activeChallenge?.title)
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

        val viewModel = createViewModel(
            repository = repository,
            territories = FakeTerritoryRepository(territories),
            progressionRepository = progressionRepo,
            modeStopCatalogRepository = catalogRepo,
        )
        subscribeUiState(viewModel)
        advanceUntilIdle()

        // Catalog sync is still suspended in flight, yet nearby stops and progression already rendered.
        assertEquals(listOf(false), catalogRepo.refreshAllCalls)
        assertFalse(refreshGate.isCompleted)
        val state = viewModel.uiState.value
        assertTrue(state.nearbyTransitState is NearbyTransitUiState.Content)
        assertEquals(2, state.filteredItems.size)
        assertEquals(4, state.progress.trackedNetworkTotalCount)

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

            val viewModel = createViewModel(
                repository = repository,
                territories = territoryRepo,
                progressionRepository = delayedProgressionRepo,
                locationRepository = locationRepository,
            )
            subscribeUiState(viewModel)

            // Location update arrives before ProgressionRepository has emitted anything.
            locationRepository.setState(fixAt(kallioPoint))
            advanceUntilIdle()

            val preProgressionState = viewModel.uiState.value
            assertFalse(preProgressionState.isCityPreview)
            assertEquals("Kallio & Sörnäinen", preProgressionState.currentTerritoryName)
            assertEquals(0, preProgressionState.progress.territoryDiscoveredCount)
            assertEquals(20, preProgressionState.progress.territoryClaimCount)
            assertEquals(2, preProgressionState.territories.size)
            assertTrue(preProgressionState.territories.all { it.status == TerritoryOverlayStatus.UNCLAIMED })

            // Now ProgressionRepository emits a Kallio discovery -> HUD & overlays update cleanly.
            delayedProgressionRepo.emit(
                ProgressionEngine.derive(
                    journeys = listOf(
                        Journey(
                            id = "j-kallio",
                            title = "Kallio stop",
                            source = JourneySource.SIMULATED,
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
            assertEquals("Kallio & Sörnäinen", postProgressionState.currentTerritoryName)
            assertEquals(1, postProgressionState.progress.territoryDiscoveredCount)
            assertEquals(20, postProgressionState.progress.territoryClaimCount)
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
            val viewModel = createViewModel(
                repository = repository,
                territories = territoryRepo,
                locationRepository = locationRepository,
            )
            subscribeUiState(viewModel)
            advanceUntilIdle()

            locationRepository.setState(fixAt(insideHslOutsideTerritories))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isCityPreview)
            assertEquals(insideHslOutsideTerritories, state.userPosition)
            assertEquals(ExploreUiState.HslServiceAreaFallbackName, state.currentTerritoryName)
            assertEquals(0, state.progress.territoryDiscoveredCount)
            assertEquals(0, state.progress.territoryClaimCount)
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

        val viewModel = createViewModel(
            repository = repository,
            territories = territoryRepo,
            progressionRepository = progressionRepo,
        )
        subscribeUiState(viewModel)
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.progress.discoveredLocationsCount)
        assertTrue(viewModel.uiState.value.territories.all { it.status == TerritoryOverlayStatus.UNCLAIMED })

        val journeyWithClaimAndInProgress = Journey(
            id = "j-1",
            title = "Central & Kallio",
            source = JourneySource.SIMULATED,
            startedAtEpochMillis = 1_000L,
            finishedAtEpochMillis = 2_000L,
            visitedStops = listOf(
                JourneyVisitedStop(
                    stopId = "HSL:1020601-platform",
                    stopName = "Rautatientori platform 1",
                    stopPosition = GeoPoint(60.1712, 24.9414),
                    stopKind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.METRO),
                    visitedAtEpochMillis = 1_100L,
                    parentStationId = "HSL:1020601",
                    parentStationName = "Rautatientori",
                    parentStationPosition = GeoPoint(60.1712, 24.9414),
                ),
                JourneyVisitedStop(
                    stopId = "HSL:1020450",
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
        assertEquals(3, updated.progress.discoveredLocationsCount)
        assertTrue(updated.progress.totalXp > 0)
        assertTrue(updated.progress.playerLevel >= 2)
        assertEquals(2, updated.progress.territoryDiscoveredCount)
        assertEquals(2, updated.progress.territoryClaimCount)
        assertEquals(
            TerritoryOverlayStatus.CLAIMED,
            updated.territories.first { it.id == "central" }.status,
        )
        assertEquals(
            TerritoryOverlayStatus.IN_PROGRESS,
            updated.territories.first { it.id == "kallio" }.status,
        )
        assertTrue(updated.mapItems.all { it.discovered })
    }

    @Test
    fun journeyUpdates_mapPersistedTrailsAndSkipShortPaths() = runTest(testDispatcher) {
        val journeyRepo = FakeJourneyRepository()
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val viewModel = createViewModel(
            repository = repository,
            territories = FakeTerritoryRepository(),
            journeyRepository = journeyRepo,
        )
        subscribeUiState(viewModel)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.journeyTrails.isEmpty())

        val validPath = listOf(
            JourneyPathPoint(GeoPoint(60.1689, 24.9317), 1_000L),
            JourneyPathPoint(GeoPoint(60.1712, 24.9414), 2_000L),
        )
        journeyRepo.setJourneys(
            listOf(
                Journey(
                    id = "j-single",
                    title = "Single point",
                    source = JourneySource.SIMULATED,
                    startedAtEpochMillis = 1_000L,
                    finishedAtEpochMillis = 1_500L,
                    visitedStops = emptyList(),
                    path = listOf(JourneyPathPoint(GeoPoint(60.1689, 24.9317), 1_000L)),
                ),
                Journey(
                    id = "j-valid",
                    title = "Kamppi to Central",
                    source = JourneySource.LIVE_GPS,
                    startedAtEpochMillis = 2_000L,
                    finishedAtEpochMillis = 3_000L,
                    visitedStops = emptyList(),
                    path = validPath,
                ),
            ),
        )
        advanceUntilIdle()

        val trails = viewModel.uiState.value.journeyTrails
        assertEquals(1, trails.size)
        assertEquals("j-valid", trails.single().id)
        assertEquals(validPath.map(JourneyPathPoint::position), trails.single().points)

        // Resetting journeys clears persisted trails immediately.
        journeyRepo.setJourneys(emptyList())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.journeyTrails.isEmpty())
    }

    @Test
    fun modeStopCatalogRefreshFailure_doesNotSurfaceErrorInUiState() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val catalogRepo = FakeModeStopCatalogRepository().apply {
            refreshFailure = IllegalStateException("offline")
        }

        val viewModel = createViewModel(
            repository = repository,
            territories = FakeTerritoryRepository(),
            modeStopCatalogRepository = catalogRepo,
        )
        subscribeUiState(viewModel)
        advanceUntilIdle()

        assertEquals(listOf(false), catalogRepo.refreshAllCalls)
        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Content)
    }

    @Test
    fun modeFilter_filtersStopsAndClearsHiddenSelection() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository())
        subscribeUiState(viewModel)
        advanceUntilIdle()

        viewModel.onSelectStop("HSL:1020601")
        advanceUntilIdle()
        assertEquals("HSL:1020601", viewModel.uiState.value.selectedStopId)

        viewModel.onSelectModeFilter(TransitMode.TRAM)
        advanceUntilIdle()
        assertEquals(TransitMode.TRAM, viewModel.uiState.value.selectedModeFilter)
        assertEquals(1, viewModel.uiState.value.filteredItems.size)
        assertEquals("HSL:1020450", viewModel.uiState.value.filteredItems.single().location.id)
        assertNull(viewModel.uiState.value.selectedStopId)

        // Selecting a mode with no matching stops sets isFilteredEmpty
        viewModel.onSelectModeFilter(TransitMode.FERRY)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isFilteredEmpty)
        assertTrue(viewModel.uiState.value.mapItems.isEmpty())

        // Tapping the active mode again clears the filter back to All
        viewModel.onSelectModeFilter(TransitMode.FERRY)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.selectedModeFilter)
        assertFalse(viewModel.uiState.value.isFilteredEmpty)
        assertEquals(2, viewModel.uiState.value.filteredItems.size)
    }

    @Test
    fun retry_forcesRefreshAndRecoversFromError() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            queuedResponses = listOf(
                Result.failure(NearbyTransitFailure.Connection(RuntimeException("offline"))),
                Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
            ),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository())
        subscribeUiState(viewModel)
        advanceUntilIdle()

        val errorState = viewModel.uiState.value.nearbyTransitState as NearbyTransitUiState.Error
        assertEquals(NearbyTransitUiError.CONNECTION, errorState.reason)
        assertTrue(errorState.retryable)

        viewModel.onRetry()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Content)
        assertEquals(listOf(false, true), repository.forceRefreshCalls)
    }

    @Test
    fun emptyResponse_setsEmptyState() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(emptyList())),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository())
        subscribeUiState(viewModel)
        advanceUntilIdle()

        assertEquals(NearbyTransitUiState.Empty, viewModel.uiState.value.nearbyTransitState)
    }

    @Test
    fun recenterMap_incrementsCounter() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(emptyList())),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository())
        subscribeUiState(viewModel)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.recenterRequest)

        viewModel.onRecenterMap()
        viewModel.onRecenterMap()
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
                    source = JourneySource.SIMULATED,
                    startedAtEpochMillis = 1_000L,
                    finishedAtEpochMillis = 2_000L,
                    visitedStops = listOf(
                        JourneyVisitedStop(
                            stopId = "HSL:1020450",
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
        val viewModel = createViewModel(
            repository = repository,
            territories = territoryRepo,
            progressionRepository = FakeProgressionRepository(initialProgression = claimedCentralProgression),
            locationRepository = locationRepository,
        )
        subscribeUiState(viewModel)
        advanceUntilIdle()

        // Default startup without device GPS fix anchors to Central Helsinki in City Preview.
        assertTrue(viewModel.uiState.value.isCityPreview)
        assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritoryName)
        assertEquals(1, viewModel.uiState.value.progress.territoryDiscoveredCount)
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
        assertEquals("Kallio & Sörnäinen", viewModel.uiState.value.currentTerritoryName)
        assertEquals(0, viewModel.uiState.value.progress.territoryDiscoveredCount)
        assertEquals(20, viewModel.uiState.value.progress.territoryClaimCount)
        assertEquals(
            TerritoryOverlayStatus.CLAIMED,
            viewModel.uiState.value.territories.first { it.id == "central" }.status,
        )

        // Device outside HSL Service Area re-anchors to Central Helsinki in City Preview.
        locationRepository.setState(fixAt(outsideHsl))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isCityPreview)
        assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritoryName)
        assertEquals(1, viewModel.uiState.value.progress.territoryDiscoveredCount)
        assertEquals(3, repository.forceRefreshCalls.size)
    }

    @Test
    fun unavailableLocation_fallsBackToCityPreviewAndReportsWhy() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository()
        val viewModel = createViewModel(
            repository = FakeNearbyTransitRepository(),
            territories = FakeTerritoryRepository(listOf(sampleTerritory(), sampleKallioTerritory())),
            locationRepository = locationRepository,
        )
        subscribeUiState(viewModel)

        listOf(LocationState.PermissionRequired, LocationState.ProviderDisabled).forEach { unavailable ->
            locationRepository.setState(fixAt(HelsinkiTestCoordinates.Kallio))
            advanceUntilIdle()
            assertEquals(HelsinkiTestCoordinates.Kallio, viewModel.uiState.value.userPosition)

            locationRepository.setState(unavailable)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isCityPreview)
            assertNull(viewModel.uiState.value.userPosition)
            assertEquals(unavailable, viewModel.uiState.value.locationState)
            assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritoryName)
        }
    }

    @Test
    fun shortMoves_keepStopsAndSelectionAndReloadOnlyAfterLeavingTheLoadedArea() = runTest(testDispatcher) {
        val start = HelsinkiTestCoordinates.Rautatientori
        val locationRepository = FakeLocationRepository(fixAt(start))
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val viewModel = createViewModel(
            repository = repository,
            territories = FakeTerritoryRepository(),
            locationRepository = locationRepository,
        )
        val states = mutableListOf<ExploreUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect(states::add) }
        advanceUntilIdle()
        viewModel.onSelectStop("HSL:1020601")
        advanceUntilIdle()
        val loadsBeforeMoving = repository.forceRefreshCalls.size
        states.clear()

        // About 55 m: the puck moves, the loaded stops still apply.
        val nearby = start.copy(latitude = start.latitude + 0.0005)
        locationRepository.setState(fixAt(nearby))
        advanceUntilIdle()
        assertEquals(nearby, viewModel.uiState.value.userPosition)
        assertEquals(loadsBeforeMoving, repository.forceRefreshCalls.size)

        // About 220 m: stops reload in the background.
        locationRepository.setState(fixAt(start.copy(latitude = start.latitude + 0.002)))
        advanceUntilIdle()
        assertEquals(loadsBeforeMoving + 1, repository.forceRefreshCalls.size)
        assertTrue(states.all { it.nearbyTransitState is NearbyTransitUiState.Content })
        assertTrue(states.all { it.selectedStopId == "HSL:1020601" })
    }

    @Test
    fun refreshLocation_asksRepositoryToCheckAccessAgain() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository()
        val viewModel = createViewModel(
            repository = FakeNearbyTransitRepository(),
            territories = FakeTerritoryRepository(),
            locationRepository = locationRepository,
        )

        viewModel.onRefreshLocation()

        assertEquals(1, locationRepository.refreshCallCount)
    }

    private fun fixAt(position: GeoPoint) =
        LocationState.Fix(position = position, accuracyMeters = 5f, timestampMillis = 1_000L)

    private fun TestScope.subscribeUiState(viewModel: ExploreViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
    }

    private fun createViewModel(
        repository: NearbyTransitRepository,
        territories: TerritoryRepository,
        progressionRepository: ProgressionRepository = FakeProgressionRepository(
            initialProgression = ProgressionEngine.derive(
                journeys = emptyList(),
                territories = territories.getTerritories(),
                modeStopCatalogs = emptyList(),
            ),
        ),
        journeyRepository: JourneyRepository = FakeJourneyRepository(),
        modeStopCatalogRepository: ModeStopCatalogRepository = FakeModeStopCatalogRepository(),
        locationRepository: LocationRepository = FakeLocationRepository(),
    ): ExploreViewModel = ExploreViewModel(
        nearbyTransitRepository = repository,
        territoryRepository = territories,
        progressionRepository = progressionRepository,
        journeyRepository = journeyRepository,
        modeStopCatalogRepository = modeStopCatalogRepository,
        locationRepository = locationRepository,
        locationResolver = ExploreLocationResolver(territories),
        dispatchers = ExploreDispatchers(
            computation = testDispatcher,
            io = testDispatcher,
        ),
    )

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
