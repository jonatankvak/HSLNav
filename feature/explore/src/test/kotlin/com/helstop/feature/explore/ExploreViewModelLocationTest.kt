package com.helstop.feature.explore

import com.helstop.core.data.nearby.NearbyTransitFailure
import com.helstop.core.data.nearby.NearbyTransitRepository
import com.helstop.core.data.territory.ServiceAreaPosition
import com.helstop.core.data.territory.TerritoryRepository
import com.helstop.core.location.LocationState
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.HelsinkiCenter
import com.helstop.core.model.NearbyTransitData
import com.helstop.core.testing.fakes.FakeLocationRepository
import com.helstop.core.testing.fakes.FakeNearbyTransitRepository
import com.helstop.core.testing.fakes.FakeTerritoryRepository
import com.helstop.core.testing.fixtures.HelsinkiTestCoordinates
import com.helstop.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.helstop.core.testing.fixtures.sampleHelsinkiTerritories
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
import org.junit.Assert.assertFalse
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
    fun withoutAUsableFix_showsCityPreviewAndReportsWhy() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository()
        val viewModel = createExploreViewModel(
            nearbyTransitRepository = FakeNearbyTransitRepository(),
            territoryRepository = FakeTerritoryRepository(sampleHelsinkiTerritories()),
            locationRepository = locationRepository,
        )
        collectUiStates(viewModel)

        listOf(
            LocationState.PermissionRequired,
            LocationState.ProviderDisabled,
            LocationState.Locating,
            fixAt(HelsinkiTestCoordinates.OutsideHslServiceArea),
        ).forEach { unusable ->
            locationRepository.setState(fixAt(HelsinkiTestCoordinates.Kallio))
            advanceUntilIdle()
            assertEquals(HelsinkiTestCoordinates.Kallio, viewModel.uiState.value.userPosition)

            locationRepository.setState(unusable)
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertTrue(state.isCityPreview)
            assertNull(state.userPosition)
            assertEquals(unusable, state.locationState)
            assertEquals(
                ExploreCurrentTerritory("Central Helsinki", milestoneCount = 16, claimCount = 24),
                state.currentTerritory,
            )
        }
    }

    @Test
    fun fixInsideTheServiceArea_isResolvedOnce() = runTest(testDispatcher) {
        val territories = CountingTerritoryRepository()
        val fix = fixAt(HelsinkiTestCoordinates.Kallio)
        val viewModel = createExploreViewModel(
            territoryRepository = territories,
            locationRepository = FakeLocationRepository(fix),
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(fix, viewModel.uiState.value.locationState)
        assertEquals("Kallio & Sörnäinen", viewModel.uiState.value.currentTerritory.name)
        assertEquals(listOf(HelsinkiTestCoordinates.Kallio), territories.located)
    }

    @Test
    fun stops_loadBeforeExploreIsShown() = runTest(testDispatcher) {
        val repository = centralHelsinkiStopsRepository()
        val locationRepository = FakeLocationRepository(fixAt(HelsinkiTestCoordinates.Kallio))
        createExploreViewModel(repository, locationRepository = locationRepository)
        advanceUntilIdle()

        val request = repository.requests.single()
        assertEquals(HelsinkiCenter, GeoPoint(request.latitude, request.longitude))
        assertFalse(locationRepository.isObserved)
    }

    @Test
    fun stops_reloadOnlyAfterMovingAHundredMetersAndKeepTheSelection() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository(fixAt(HelsinkiCenter))
        val repository = centralHelsinkiStopsRepository()
        val viewModel = createExploreViewModel(repository, locationRepository = locationRepository)
        val states = collectUiStates(viewModel)
        advanceUntilIdle()
        viewModel.onAction(ExploreEvent.SelectStop("HSL:1000103"))
        advanceUntilIdle()
        states.clear()

        // The puck moves, the loaded stops still apply.
        val nearby = HelsinkiCenter.north(meters = 95)
        locationRepository.setState(fixAt(nearby))
        advanceUntilIdle()
        assertEquals(nearby, viewModel.uiState.value.userPosition)
        assertEquals(1, repository.requests.size)

        // Stops reload in the background.
        locationRepository.setState(fixAt(HelsinkiCenter.north(meters = 105)))
        advanceUntilIdle()
        assertEquals(2, repository.requests.size)
        assertTrue(states.all { it.nearbyTransitState is NearbyTransitUiState.Content })
        assertTrue(states.all { it.selectedStopId == "HSL:1000103" })
    }

    @Test
    fun loadedStops_stayVisibleUntilThePlayerIsEightHundredMetersAway() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository(fixAt(HelsinkiCenter))
        val viewModel = createExploreViewModel(locationRepository = locationRepository)
        val states = collectUiStates(viewModel)
        advanceUntilIdle()
        viewModel.onAction(ExploreEvent.SelectStop("HSL:1000103"))
        advanceUntilIdle()
        states.clear()

        val stillNearby = HelsinkiCenter.north(meters = 790)
        locationRepository.setState(fixAt(stillNearby))
        advanceUntilIdle()
        assertTrue(states.all { it.nearbyTransitState is NearbyTransitUiState.Content })
        states.clear()

        val farAway = stillNearby.north(meters = 810)
        locationRepository.setState(fixAt(farAway))
        advanceUntilIdle()
        // The new position never shows with the old stops.
        val firstAtNewPosition = states.first { it.userPosition == farAway }
        assertEquals(NearbyTransitUiState.Loading, firstAtNewPosition.nearbyTransitState)
        assertTrue(firstAtNewPosition.stops.nearby.isEmpty())
        assertNull(firstAtNewPosition.selectedStopId)
        assertTrue(states.last().nearbyTransitState is NearbyTransitUiState.Content)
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
        assertEquals(
            NearbyTransitUiState.Content(StopsFreshness.OFFLINE),
            viewModel.uiState.value.nearbyTransitState,
        )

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

private fun GeoPoint.north(meters: Int) = copy(latitude = latitude + meters / 111_195.0)

private class CountingTerritoryRepository(
    private val delegate: TerritoryRepository = FakeTerritoryRepository(sampleHelsinkiTerritories()),
) : TerritoryRepository by delegate {
    val located = mutableListOf<GeoPoint>()

    override suspend fun locateInServiceArea(position: GeoPoint): ServiceAreaPosition? {
        located += position
        return delegate.locateInServiceArea(position)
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
