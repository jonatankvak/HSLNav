package com.proj.hslnav.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.maps.JourneyTrail
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryProgress
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo
import com.proj.hslnav.core.model.groupNearbyByStation
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ExploreDispatchers(
    val computation: CoroutineDispatcher = Dispatchers.Default,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

private data class ExploreLocalState(
    val nearbyTransitState: NearbyTransitUiState = NearbyTransitUiState.Loading,
    val selectedModeFilter: TransitMode? = null,
    val selectedStopId: String? = null,
    val recenterRequest: Int = 0,
)

private data class ExploreProgressionState(
    val progression: PlayerProgression,
    val territoryOverlays: List<TerritoryOverlay>,
    val discoveredLocationIds: Set<String>,
)

private val logger = Logger.getLogger("ExploreViewModel")

private fun logStreamFailure(stream: String, error: Throwable) {
    logger.log(Level.WARNING, "Explore $stream stream failed; keeping the last known value", error)
}

@HiltViewModel
class ExploreViewModel internal constructor(
    private val nearbyTransitRepository: NearbyTransitRepository,
    private val territoryRepository: TerritoryRepository,
    private val progressionRepository: ProgressionRepository,
    private val journeyRepository: JourneyRepository,
    private val modeStopCatalogRepository: ModeStopCatalogRepository,
    private val locationRepository: LocationRepository,
    private val locationResolver: ExploreLocationResolver,
    private val dispatchers: ExploreDispatchers,
) : ViewModel() {

    @Inject
    constructor(
        nearbyTransitRepository: NearbyTransitRepository,
        territoryRepository: TerritoryRepository,
        progressionRepository: ProgressionRepository,
        journeyRepository: JourneyRepository,
        modeStopCatalogRepository: ModeStopCatalogRepository,
        locationRepository: LocationRepository,
        locationResolver: ExploreLocationResolver,
    ) : this(
        nearbyTransitRepository = nearbyTransitRepository,
        territoryRepository = territoryRepository,
        progressionRepository = progressionRepository,
        journeyRepository = journeyRepository,
        modeStopCatalogRepository = modeStopCatalogRepository,
        locationRepository = locationRepository,
        locationResolver = locationResolver,
        dispatchers = ExploreDispatchers(),
    )

    private val localState = MutableStateFlow(ExploreLocalState())
    private var loadJob: Job? = null
    private var nearbyTransitPosition = HelsinkiCenter
    private var loadedStopsPosition = HelsinkiCenter

    // Each input keeps its last good value while Explore is unsubscribed, so returning to the
    // screen never replaces a player's progress with the new-player placeholder.
    private val progressionState: StateFlow<ExploreProgressionState> =
        progressionRepository.observeProgression()
            .map(::toProgressionState)
            .catch { error -> logStreamFailure("progression", error) }
            .flowOn(dispatchers.computation)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), initialProgressionState())

    private val journeyTrails: StateFlow<List<JourneyTrail>> =
        journeyRepository.observeJourneys()
            .map(List<Journey>::toExploreJourneyTrails)
            .catch { error -> logStreamFailure("journeys", error) }
            .flowOn(dispatchers.computation)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    // Collecting again starts with Locating, so keep the last fix until a new one arrives.
    private val locationState: StateFlow<LocationState> =
        locationRepository.observeLocation()
            .filterNot { it == LocationState.Locating && hasFix() }
            .onEach(::updateNearbyTransitPosition)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), LocationState.Locating)

    val uiState: StateFlow<ExploreUiState> =
        combine(localState, locationState, progressionState, journeyTrails, ::buildUiState)
            .flowOn(dispatchers.computation)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(StopTimeoutMillis),
                initialValue = buildUiState(
                    local = localState.value,
                    locationState = locationState.value,
                    progressionState = progressionState.value,
                    journeyTrails = journeyTrails.value,
                ),
            )

    init {
        viewModelScope.launch {
            withContext(dispatchers.io) {
                modeStopCatalogRepository.refreshAllModeStopCatalogs(forceRefresh = false)
            }
        }
        loadNearbyTransit(forceRefresh = false)
    }

    fun onRefreshLocation() {
        locationRepository.refresh()
    }

    fun onSelectModeFilter(mode: TransitMode?) {
        localState.update { current ->
            val nextFilter = if (mode != null && current.selectedModeFilter == mode) null else mode
            val groupedItems = (current.nearbyTransitState as? NearbyTransitUiState.Content)
                ?.items
                ?.groupNearbyByStation()
                .orEmpty()
            val nextFiltered = nextFilter?.let { filter ->
                groupedItems.filter { filter in it.location.modes }
            } ?: groupedItems
            val keepSelection = current.selectedStopId != null &&
                nextFiltered.any { it.location.id == current.selectedStopId }
            current.copy(
                selectedModeFilter = nextFilter,
                selectedStopId = if (keepSelection) current.selectedStopId else null,
            )
        }
    }

    fun onSelectStop(stopId: String?) {
        localState.update { it.copy(selectedStopId = stopId) }
    }

    fun onRecenterMap() {
        localState.update { it.copy(recenterRequest = it.recenterRequest + 1) }
    }

    fun onRetry() {
        loadNearbyTransit(forceRefresh = true)
    }

    private fun hasFix(): Boolean = locationState.value is LocationState.Fix

    private fun updateNearbyTransitPosition(locationState: LocationState) {
        val position = locationResolver.resolve(locationState) ?: HelsinkiCenter
        val movedMeters = position.distanceMetersTo(nearbyTransitPosition)
        if (movedMeters < NearbyReloadDistanceMeters) return

        // Let a running load finish, or a fast ride on a slow network would cancel every one of them.
        // The next fix, a few seconds later, loads the new position.
        val isShortMove = locationState is LocationState.Fix && movedMeters < DefaultSearchRadiusMeters
        if (isShortMove && loadJob?.isActive == true) return

        nearbyTransitPosition = position
        // Stops loaded close by are still nearby, so they stay visible while reloading.
        val keepCurrentStops = position.distanceMetersTo(loadedStopsPosition) < DefaultSearchRadiusMeters
        loadNearbyTransit(forceRefresh = false, keepCurrentStops = keepCurrentStops)
    }

    private fun loadNearbyTransit(forceRefresh: Boolean, keepCurrentStops: Boolean = false) {
        loadJob?.cancel()
        val position = nearbyTransitPosition
        if (!keepCurrentStops) {
            localState.update {
                it.copy(
                    nearbyTransitState = NearbyTransitUiState.Loading,
                    selectedStopId = null,
                )
            }
        }
        loadJob = viewModelScope.launch {
            val result = withContext(dispatchers.io) {
                nearbyTransitRepository.getNearbyTransit(
                    latitude = position.latitude,
                    longitude = position.longitude,
                    radiusMeters = DefaultSearchRadiusMeters,
                    forceRefresh = forceRefresh,
                )
            }
            if (result.isSuccess) loadedStopsPosition = position
            localState.update { current ->
                if (keepCurrentStops &&
                    result.isFailure &&
                    current.nearbyTransitState is NearbyTransitUiState.Content
                ) {
                    current
                } else {
                    current.copy(nearbyTransitState = result.toNearbyTransitUiState())
                }
            }
        }
    }

    private fun initialProgressionState(): ExploreProgressionState = toProgressionState(
        ProgressionEngine.derive(
            journeys = emptyList(),
            territories = territoryRepository.getTerritories(),
            modeStopCatalogs = emptyList(),
        ),
    )

    private fun toProgressionState(progression: PlayerProgression) = ExploreProgressionState(
        progression = progression,
        territoryOverlays = progression.territoryProgress
            .map(TerritoryProgress::toExploreTerritoryOverlay)
            .ifEmpty { territoryRepository.getTerritories().map(Territory::toUnclaimedTerritoryOverlay) },
        discoveredLocationIds = progression.toDiscoveredLocationIds(),
    )

    private fun buildUiState(
        local: ExploreLocalState,
        locationState: LocationState,
        progressionState: ExploreProgressionState,
        journeyTrails: List<JourneyTrail>,
    ): ExploreUiState {
        val userPosition = locationResolver.resolve(locationState)
        val currentTerritory = territoryRepository.findTerritory(userPosition ?: HelsinkiCenter)
        val territoryLabel = currentTerritory?.name
            ?: if (userPosition == null) {
                ExploreUiState.DefaultTerritoryName
            } else {
                ExploreUiState.HslServiceAreaFallbackName
            }
        return ExploreUiState(
            nearbyTransitState = local.nearbyTransitState,
            selectedModeFilter = local.selectedModeFilter,
            userPosition = userPosition,
            locationState = locationState,
            recenterRequest = local.recenterRequest,
            territories = progressionState.territoryOverlays,
            journeyTrails = journeyTrails,
            currentTerritoryName = territoryLabel,
            progress = progressionState.progression.toExploreProgressUiModel(
                currentTerritoryId = currentTerritory?.id,
                currentTerritoryFallbackClaimCount = currentTerritory?.claimDiscoveryCount ?: 0,
            ),
            discoveredLocationIds = progressionState.discoveredLocationIds,
            selectedStopId = local.selectedStopId,
        )
    }

    companion object {
        const val DefaultSearchRadiusMeters = 800
        private const val NearbyReloadDistanceMeters = 100
        private const val StopTimeoutMillis = 5_000L
    }
}
