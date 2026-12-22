package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.nearby.NearbyTransitFailure
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiTerritory
import com.proj.hslnav.core.testing.fixtures.sampleHelsinkiTerritories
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
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val territories = FakeTerritoryRepository(sampleHelsinkiTerritories())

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
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository())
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
            queuedResponses = listOf(
                Result.failure(NearbyTransitFailure.Connection(RuntimeException("offline"))),
                Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
            ),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository())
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
        advanceUntilIdle()

        assertEquals(NearbyTransitUiState.Empty, viewModel.uiState.value.nearbyTransitState)
    }

    @Test
    fun recenterMap_incrementsCounter() = runTest(testDispatcher) {
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(emptyList())),
        )
        val viewModel = createViewModel(repository, FakeTerritoryRepository())
        assertEquals(0, viewModel.uiState.value.recenterRequest)

        viewModel.onRecenterMap()
        viewModel.onRecenterMap()
        assertEquals(2, viewModel.uiState.value.recenterRequest)
    }

    @Test
    fun deviceLocationUpdates_applyHslGeofenceAndReloadWhenAnchorChanges() = runTest(testDispatcher) {
        val kallioPoint = HelsinkiTestCoordinates.Kallio
        val outsideHsl = HelsinkiTestCoordinates.OutsideHslServiceArea
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
        )
        val viewModel = createViewModel(
            repository,
            FakeTerritoryRepository(listOf(sampleCentralHelsinkiTerritory())),
        )
        advanceUntilIdle()

        // Default startup without device GPS fix anchors to Central Helsinki in City Preview.
        assertTrue(viewModel.uiState.value.isCityPreview)

        // Device inside HSL Service Area clears City Preview and reloads around device position.
        viewModel.onDeviceLocationUpdated(kallioPoint)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isCityPreview)
        assertEquals(kallioPoint, viewModel.uiState.value.userPosition)

        // Device outside HSL Service Area re-anchors to Central Helsinki in City Preview.
        viewModel.onDeviceLocationUpdated(outsideHsl)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isCityPreview)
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
}
