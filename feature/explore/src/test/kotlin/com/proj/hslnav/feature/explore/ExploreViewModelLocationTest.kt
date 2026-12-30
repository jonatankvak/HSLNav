package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.nearby.NearbyTransitFailure
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.proj.hslnav.core.testing.fixtures.sampleKallioTerritory
import com.proj.hslnav.core.testing.fixtures.sampleTerritory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Covers how location states and fixes move Explore and reload nearby stops. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelLocationTest {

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
    fun unavailableLocation_fallsBackToCityPreviewAndReportsWhy() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository()
        val viewModel = createExploreViewModel(
            nearbyTransitRepository = FakeNearbyTransitRepository(),
            territoryRepository = FakeTerritoryRepository(listOf(sampleTerritory(), sampleKallioTerritory())),
            locationRepository = locationRepository,
        )
        collectUiStates(viewModel)

        listOf(LocationState.PermissionRequired, LocationState.ProviderDisabled).forEach { unavailable ->
            locationRepository.setState(fixAt(HelsinkiTestCoordinates.Kallio))
            advanceUntilIdle()
            assertEquals(HelsinkiTestCoordinates.Kallio, viewModel.uiState.value.userPosition)

            locationRepository.setState(unavailable)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isCityPreview)
            assertNull(viewModel.uiState.value.userPosition)
            assertEquals(unavailable, viewModel.uiState.value.locationState)
            assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritory.name)
        }
    }

    @Test
    fun shortMoves_keepStopsAndSelectionAndReloadOnlyAfterLeavingTheLoadedArea() = runTest(testDispatcher) {
        val start = HelsinkiCenter
        val locationRepository = FakeLocationRepository(fixAt(start))
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val viewModel = createExploreViewModel(
            nearbyTransitRepository = repository,
            locationRepository = locationRepository,
        )
        val states = collectUiStates(viewModel)
        advanceUntilIdle()
        viewModel.onSelectStop("HSL:1000103")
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
        assertTrue(states.all { it.selectedStopId == "HSL:1000103" })
    }

    @Test
    fun firstUserFixNearHelsinkiCenter_isNotDroppedWhileInitialLoadRuns() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository()
        val repository = SlowNearbyTransitRepository(delayMillis = 8_000)
        val viewModel = createExploreViewModel(repository, locationRepository = locationRepository)
        collectUiStates(viewModel)
        advanceTimeBy(1_000)

        // About 330 m north of HelsinkiCenter (< 800 m search radius, >= 100 m reload distance).
        val kamppiFix = HelsinkiCenter.copy(latitude = HelsinkiCenter.latitude + 0.003)
        locationRepository.setState(fixAt(kamppiFix))
        advanceUntilIdle()

        assertEquals(kamppiFix.latitude, repository.lastLoadedLatitude, 0.00001)
        assertEquals(1, repository.finishedLoads)
    }

    @Test
    fun fixesDuringASlowLoad_letItFinishAndThenReloadForTheNewPosition() = runTest(testDispatcher) {
        val start = HelsinkiCenter
        val locationRepository = FakeLocationRepository(fixAt(start))
        val repository = SlowNearbyTransitRepository(delayMillis = 8_000)
        val viewModel = createExploreViewModel(repository, locationRepository = locationRepository)
        collectUiStates(viewModel)
        advanceUntilIdle()
        val loadsBeforeMoving = repository.finishedLoads

        // 220 m every 5 seconds, faster than each load finishes.
        repeat(4) { step ->
            locationRepository.setState(fixAt(start.copy(latitude = start.latitude + 0.002 * (step + 1))))
            advanceTimeBy(5_000)
        }
        advanceUntilIdle()

        assertEquals(loadsBeforeMoving + 2, repository.finishedLoads)
        assertEquals(start.latitude + 0.002 * 3, repository.lastLoadedLatitude, 0.00001)
    }

    @Test
    fun failedReloads_keepStopsOnlyWhileTheyAreStillNearby() = runTest(testDispatcher) {
        val start = HelsinkiCenter
        val locationRepository = FakeLocationRepository(fixAt(start))
        val repository = FakeNearbyTransitRepository(
            queuedResponses = listOf(Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems()))),
            defaultResponse = Result.failure(NearbyTransitFailure.Connection(RuntimeException("offline"))),
        )
        val viewModel = createExploreViewModel(repository, locationRepository = locationRepository)
        advanceUntilIdle()
        collectUiStates(viewModel)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Content)

        locationRepository.setState(fixAt(start.copy(latitude = start.latitude + 0.002)))
        advanceUntilIdle()

        assertEquals(2, repository.forceRefreshCalls.size)
        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Content)

        // Four moves of about 220 m leave the 800 m area around the loaded stops.
        for (step in 2..4) {
            locationRepository.setState(fixAt(start.copy(latitude = start.latitude + 0.002 * step)))
            advanceUntilIdle()
        }
        assertTrue(viewModel.uiState.value.nearbyTransitState is NearbyTransitUiState.Error)
    }

    @Test
    fun refreshLocation_asksRepositoryToCheckAccessAgain() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository()
        val viewModel = createExploreViewModel(
            nearbyTransitRepository = FakeNearbyTransitRepository(),
            locationRepository = locationRepository,
        )

        viewModel.onRefreshLocation()

        assertEquals(1, locationRepository.refreshCallCount)
    }
}

private class SlowNearbyTransitRepository(private val delayMillis: Long) : NearbyTransitRepository {
    var finishedLoads = 0
        private set
    var lastLoadedLatitude = 0.0
        private set

    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): Result<NearbyTransitData> {
        delay(delayMillis)
        finishedLoads++
        lastLoadedLatitude = latitude
        return Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems()))
    }
}
