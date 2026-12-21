package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.nearby.NearbyTransitFailure
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.territory.TerritoryMatcher
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
            responses = ArrayDeque(listOf(Result.success(NearbyTransitData(sampleItems())))),
        )
        val territories = FakeTerritoryRepository(listOf(centralTerritory(), kallioTerritory()))

        val viewModel = createViewModel(repository, territories)
        assertEquals(NearbyTransitUiState.Loading, viewModel.uiState.value.nearbyTransitState)
        assertEquals("Central Helsinki", viewModel.uiState.value.currentTerritoryName)
        assertEquals(2, viewModel.uiState.value.territories.size)
        assertEquals(
            TerritoryOverlayStatus.IN_PROGRESS,
            viewModel.uiState.value.territories.first { it.id == "central" }.status,
        )
        assertEquals(
            TerritoryOverlayStatus.UNCLAIMED,
            viewModel.uiState.value.territories.first { it.id == "kallio" }.status,
        )

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.nearbyTransitState is NearbyTransitUiState.Content)
        assertEquals(2, state.filteredItems.size)
        assertEquals(2, state.mapItems.size)
        assertFalse(repository.forceRefreshCalls.single())
    }

    @Test
    fun modeFilter_filtersStopsAndClearsHiddenSelection() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            responses = ArrayDeque(listOf(Result.success(NearbyTransitData(sampleItems())))),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository(emptyList()))
        advanceUntilIdle()

        viewModel.onSelectStop("HSL:1020601")
        assertEquals("HSL:1020601", viewModel.uiState.value.selectedStopId)

        viewModel.onSelectModeFilter(TransitMode.TRAM)
        assertEquals(TransitMode.TRAM, viewModel.uiState.value.selectedModeFilter)
        assertEquals(1, viewModel.uiState.value.filteredItems.size)
        assertEquals("HSL:1020450", viewModel.uiState.value.filteredItems.single().location.id)
        assertNull(viewModel.uiState.value.selectedStopId)

        // Selecting a mode with no matching stops sets isFilteredEmpty
        viewModel.onSelectModeFilter(TransitMode.FERRY)
        assertTrue(viewModel.uiState.value.isFilteredEmpty)
        assertTrue(viewModel.uiState.value.mapItems.isEmpty())

        // Tapping the active mode again clears the filter back to All
        viewModel.onSelectModeFilter(TransitMode.FERRY)
        assertNull(viewModel.uiState.value.selectedModeFilter)
        assertFalse(viewModel.uiState.value.isFilteredEmpty)
        assertEquals(2, viewModel.uiState.value.filteredItems.size)
    }

    @Test
    fun retry_forcesRefreshAndRecoversFromError() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            responses = ArrayDeque(
                listOf(
                    Result.failure(NearbyTransitFailure.Connection(RuntimeException("offline"))),
                    Result.success(NearbyTransitData(sampleItems())),
                ),
            ),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository(emptyList()))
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
            responses = ArrayDeque(listOf(Result.success(NearbyTransitData(emptyList())))),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository(emptyList()))
        advanceUntilIdle()

        assertEquals(NearbyTransitUiState.Empty, viewModel.uiState.value.nearbyTransitState)
    }

    @Test
    fun recenterMap_incrementsCounter() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            responses = ArrayDeque(listOf(Result.success(NearbyTransitData(emptyList())))),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository(emptyList()))
        assertEquals(0, viewModel.uiState.value.recenterRequest)

        viewModel.onRecenterMap()
        viewModel.onRecenterMap()
        assertEquals(2, viewModel.uiState.value.recenterRequest)
    }

    @Test
    fun deviceLocationUpdates_applyHslGeofenceAndReloadWhenAnchorChanges() = runTest(testDispatcher) {
        val kallioPoint = GeoPoint(latitude = 60.1840, longitude = 24.9500)
        val outsideHsl = GeoPoint(latitude = 37.4220, longitude = -122.0841)
        val repository = FakeNearbyTransitRepository(
            responses = ArrayDeque(
                listOf(
                    Result.success(NearbyTransitData(sampleItems())),
                    Result.success(NearbyTransitData(sampleItems())),
                    Result.success(NearbyTransitData(sampleItems())),
                ),
            ),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository(listOf(centralTerritory())))
        advanceUntilIdle()

        // Default startup without device GPS fix anchors to Central Helsinki remotely.
        assertTrue(viewModel.uiState.value.isExploringRemotely)

        // Device inside HSL Region clears remote mode and reloads around device position.
        viewModel.onDeviceLocationUpdated(kallioPoint)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isExploringRemotely)
        assertEquals(kallioPoint, viewModel.uiState.value.userPosition)

        // Device outside HSL Region re-anchors to Central Helsinki with remote indicator.
        viewModel.onDeviceLocationUpdated(outsideHsl)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isExploringRemotely)
        assertEquals(3, repository.forceRefreshCalls.size)
    }

    private fun createViewModel(
        repository: NearbyTransitRepository,
        territories: TerritoryRepository,
    ): ExploreViewModel = ExploreViewModel(
        nearbyTransitRepository = repository,
        territoryRepository = territories,
        locationResolver = ExploreLocationResolver(territories),
    )

    private fun sampleItems(): List<NearbyTransitItem> = listOf(
        NearbyTransitItem(
            location = TransitLocation(
                id = "HSL:1020601",
                name = "Rautatientori",
                position = GeoPoint(latitude = 60.1712, longitude = 24.9414),
                kind = TransitLocationKind.STATION,
                modes = setOf(TransitMode.METRO),
            ),
            walkingDistanceMeters = 120,
        ),
        NearbyTransitItem(
            location = TransitLocation(
                id = "HSL:1020450",
                name = "Lasipalatsi",
                position = GeoPoint(latitude = 60.1704, longitude = 24.9369),
                kind = TransitLocationKind.STOP,
                modes = setOf(TransitMode.TRAM, TransitMode.BUS),
            ),
            walkingDistanceMeters = 190,
        ),
    )

    private fun centralTerritory(): Territory = Territory(
        id = "central",
        name = "Central Helsinki",
        description = "Central district",
        targetDiscoveryCount = 16,
        claimDiscoveryCount = 24,
        polygons = listOf(
            TerritoryPolygon(
                exteriorRing = listOf(
                    GeoPoint(60.16, 24.92),
                    GeoPoint(60.18, 24.92),
                    GeoPoint(60.18, 24.96),
                    GeoPoint(60.16, 24.96),
                ),
            ),
        ),
    )

    private fun kallioTerritory(): Territory = Territory(
        id = "kallio",
        name = "Kallio & Sörnäinen",
        description = "Kallio district",
        targetDiscoveryCount = 12,
        claimDiscoveryCount = 20,
        polygons = listOf(
            TerritoryPolygon(
                exteriorRing = listOf(
                    GeoPoint(60.18, 24.94),
                    GeoPoint(60.19, 24.94),
                    GeoPoint(60.19, 24.97),
                    GeoPoint(60.18, 24.97),
                ),
            ),
        ),
    )

    private class FakeNearbyTransitRepository(
        private val responses: ArrayDeque<Result<NearbyTransitData>>,
    ) : NearbyTransitRepository {
        val forceRefreshCalls = mutableListOf<Boolean>()

        override suspend fun getNearbyTransit(
            latitude: Double,
            longitude: Double,
            radiusMeters: Int,
            forceRefresh: Boolean,
        ): Result<NearbyTransitData> {
            forceRefreshCalls += forceRefresh
            return responses.removeFirst()
        }
    }

    private class FakeTerritoryRepository(
        private val territories: List<Territory>,
    ) : TerritoryRepository {
        override fun getTerritories(): List<Territory> = territories

        override fun findTerritory(position: GeoPoint): Territory? =
            TerritoryMatcher.findTerritory(position, territories)
    }
}
