package com.proj.hslnav.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TransitMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val nearbyTransitRepository: NearbyTransitRepository,
    private val territoryRepository: TerritoryRepository,
    private val locationResolver: ExploreLocationResolver,
) : ViewModel() {

    private val _uiState = MutableStateFlow(createInitialState(devicePosition = null))
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadNearbyTransit(forceRefresh = false)
    }

    fun onDeviceLocationUpdated(devicePosition: GeoPoint?) {
        val resolved = locationResolver.resolve(devicePosition)
        val previousPosition = _uiState.value.userPosition
        _uiState.update { it.withResolvedLocation(resolved) }
        if (resolved.anchorPosition != previousPosition) {
            loadNearbyTransit(forceRefresh = false)
        }
    }

    fun onSelectModeFilter(mode: TransitMode?) {
        _uiState.update { current ->
            val nextFilter = if (mode != null && current.selectedModeFilter == mode) null else mode
            val nextState = current.copy(selectedModeFilter = nextFilter)
            val keepSelection = nextState.selectedStopId != null &&
                nextState.filteredItems.any { it.location.id == nextState.selectedStopId }
            if (keepSelection) nextState else nextState.copy(selectedStopId = null)
        }
    }

    fun onSelectStop(stopId: String?) {
        _uiState.update { it.copy(selectedStopId = stopId) }
    }

    fun onRecenterMap() {
        _uiState.update { it.copy(recenterRequest = it.recenterRequest + 1) }
    }

    fun onRetry() {
        loadNearbyTransit(forceRefresh = true)
    }

    private fun loadNearbyTransit(forceRefresh: Boolean) {
        loadJob?.cancel()
        val position = _uiState.value.userPosition
        _uiState.update {
            it.copy(
                nearbyTransitState = NearbyTransitUiState.Loading,
                selectedStopId = null,
            )
        }
        loadJob = viewModelScope.launch {
            val result = nearbyTransitRepository.getNearbyTransit(
                latitude = position.latitude,
                longitude = position.longitude,
                radiusMeters = DefaultSearchRadiusMeters,
                forceRefresh = forceRefresh,
            )
            _uiState.update { current ->
                current.copy(nearbyTransitState = result.toNearbyTransitUiState())
            }
        }
    }

    private fun createInitialState(devicePosition: GeoPoint?): ExploreUiState =
        ExploreUiState().withResolvedLocation(locationResolver.resolve(devicePosition))

    private fun ExploreUiState.withResolvedLocation(
        resolved: ResolvedExploreLocation,
    ): ExploreUiState {
        val currentTerritory = territoryRepository.findTerritory(resolved.anchorPosition)
        val overlays = territoryRepository.getTerritories().map { territory ->
            territory.toOverlay(isCurrent = territory.id == currentTerritory?.id)
        }
        return copy(
            userPosition = resolved.anchorPosition,
            isExploringRemotely = resolved.isExploringRemotely,
            territories = overlays,
            currentTerritoryName = currentTerritory?.name ?: ExploreUiState.DefaultTerritoryName,
        )
    }

    private fun Territory.toOverlay(isCurrent: Boolean): TerritoryOverlay = TerritoryOverlay(
        id = id,
        name = name,
        rings = polygons.map { it.exteriorRing },
        status = if (isCurrent) TerritoryOverlayStatus.IN_PROGRESS else TerritoryOverlayStatus.UNCLAIMED,
    )

    companion object {
        const val DefaultSearchRadiusMeters = 800
    }
}
