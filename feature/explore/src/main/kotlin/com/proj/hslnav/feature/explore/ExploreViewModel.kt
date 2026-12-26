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
import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.NearbyTransitItem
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flow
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
    val groupedNearbyItems: List<NearbyTransitItem> = emptyList(),
    val selectedModeFilter: TransitMode? = null,
    val filteredItems: List<NearbyTransitItem> = emptyList(),
    val selectedStopId: String? = null,
    val recenterRequest: Int = 0,
) {
    fun withNearbyLoading(): ExploreLocalState = copy(
        nearbyTransitState = NearbyTransitUiState.Loading,
        groupedNearbyItems = emptyList(),
        filteredItems = emptyList(),
        selectedStopId = null,
    )

    fun withNearbyTransitState(
        nextState: NearbyTransitUiState,
        groupedItems: List<NearbyTransitItem>,
    ): ExploreLocalState {
        val filtered = filterNearbyItems(groupedItems, selectedModeFilter)
        val keepSelection = selectedStopId != null && filtered.any { it.location.id == selectedStopId }
        return copy(
            nearbyTransitState = nextState,
            groupedNearbyItems = groupedItems,
            filteredItems = filtered,
            selectedStopId = if (keepSelection) selectedStopId else null,
        )
    }

    fun withModeFilter(mode: TransitMode?): ExploreLocalState {
        val nextFilter = if (mode != null && selectedModeFilter == mode) null else mode
        val nextFiltered = filterNearbyItems(groupedNearbyItems, nextFilter)
        val keepSelection = selectedStopId != null && nextFiltered.any { it.location.id == selectedStopId }
        return copy(
            selectedModeFilter = nextFilter,
            filteredItems = nextFiltered,
            selectedStopId = if (keepSelection) selectedStopId else null,
        )
    }
}

private data class ExploreProgressionState(
    val progression: PlayerProgression,
    val territoryOverlays: List<TerritoryOverlay>,
    val discoveredLocationIds: Set<String>,
)

private data class ExploreUiInputs(
    val local: ExploreLocalState,
    val locationState: LocationState,
    val progressionState: ExploreProgressionState,
    val journeyTrails: List<JourneyTrail>,
)

private data class CachedMapItems(
    val filteredItems: List<NearbyTransitItem> = emptyList(),
    val discoveredLocationIds: Set<String> = emptySet(),
    val mapItems: List<TransitMapItem> = emptyList(),
) {
    fun resolve(
        nextFilteredItems: List<NearbyTransitItem>,
        nextDiscoveredIds: Set<String>,
    ): CachedMapItems = if (filteredItems === nextFilteredItems && discoveredLocationIds === nextDiscoveredIds) {
        this
    } else {
        CachedMapItems(
            filteredItems = nextFilteredItems,
            discoveredLocationIds = nextDiscoveredIds,
            mapItems = nextFilteredItems.toGroupedExploreMapItems(discoveredLocationIds = nextDiscoveredIds),
        )
    }
}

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
    private var nearbyTransitHasUserFix = false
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
        combine(localState, locationState, progressionState, journeyTrails, ::ExploreUiInputs)
            .mapWithMemoizedMapItems(::buildUiState)
            .flowOn(dispatchers.computation)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(StopTimeoutMillis),
                initialValue = buildUiState(
                    inputs = ExploreUiInputs(
                        local = localState.value,
                        locationState = locationState.value,
                        progressionState = progressionState.value,
                        journeyTrails = journeyTrails.value,
                    ),
                    mapItems = emptyList(),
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
        localState.update { current -> current.withModeFilter(mode) }
    }

    fun onSelectStop(stopId: String?) {
        localState.update { it.copy(selectedStopId = stopId) }
    }

    fun onRecenterMap() {
        localState.update { it.copy(recenterRequest = it.recenterRequest + 1) }
    }

    fun onRetry() {
        localState.update { current ->
            if (current.nearbyTransitState is NearbyTransitUiState.Content) {
                current
            } else {
                current.withNearbyLoading()
            }
        }
        loadNearbyTransit(forceRefresh = true)
    }

    private fun hasFix(): Boolean = locationState.value is LocationState.Fix

    private fun updateNearbyTransitPosition(locationState: LocationState) {
        val resolvedUserPosition = locationResolver.resolve(locationState)
        val position = resolvedUserPosition ?: HelsinkiCenter
        val movedMeters = position.distanceMetersTo(nearbyTransitPosition)
        val isFirstUserFix = resolvedUserPosition != null && !nearbyTransitHasUserFix
        if (movedMeters < NearbyReloadDistanceMeters) {
            if (resolvedUserPosition != null) nearbyTransitHasUserFix = true
            return
        }

        // Let a running load finish during a fast ride, except when replacing the initial
        // HelsinkiCenter fallback with the player's first resolved GPS fix.
        val isShortMove = !isFirstUserFix &&
            locationState is LocationState.Fix &&
            movedMeters < DefaultSearchRadiusMeters
        if (isShortMove && loadJob?.isActive == true) return

        nearbyTransitPosition = position
        nearbyTransitHasUserFix = resolvedUserPosition != null
        // Stops loaded close by are still nearby, so they stay visible while reloading.
        if (position.distanceMetersTo(loadedStopsPosition) >= DefaultSearchRadiusMeters) {
            localState.update { it.withNearbyLoading() }
        }
        loadNearbyTransit(forceRefresh = false)
    }

    private fun loadNearbyTransit(forceRefresh: Boolean) {
        loadJob?.cancel()
        val position = nearbyTransitPosition
        loadJob = viewModelScope.launch {
            val result = withContext(dispatchers.io) {
                nearbyTransitRepository.getNearbyTransit(
                    latitude = position.latitude,
                    longitude = position.longitude,
                    radiusMeters = DefaultSearchRadiusMeters,
                    forceRefresh = forceRefresh,
                )
            }
            val (nextNearbyState, groupedItems) = withContext(dispatchers.computation) {
                val state = result.toNearbyTransitUiState()
                val grouped = (state as? NearbyTransitUiState.Content)
                    ?.items
                    ?.groupNearbyByStation()
                    .orEmpty()
                state to grouped
            }
            if (result.isSuccess) loadedStopsPosition = position
            localState.update { current ->
                val hasStops = current.nearbyTransitState is NearbyTransitUiState.Content
                if (result.isFailure && hasStops) {
                    current
                } else {
                    current.withNearbyTransitState(nextNearbyState, groupedItems)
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
        inputs: ExploreUiInputs,
        mapItems: List<TransitMapItem>,
    ): ExploreUiState {
        val userPosition = locationResolver.resolve(inputs.locationState)
        val currentTerritory = territoryRepository.findTerritory(userPosition ?: HelsinkiCenter)
        val territoryLabel = currentTerritory?.name
            ?: if (userPosition == null) {
                ExploreUiState.DefaultTerritoryName
            } else {
                ExploreUiState.HslServiceAreaFallbackName
            }
        return ExploreUiState(
            nearbyTransitState = inputs.local.nearbyTransitState,
            selectedModeFilter = inputs.local.selectedModeFilter,
            userPosition = userPosition,
            locationState = inputs.locationState,
            recenterRequest = inputs.local.recenterRequest,
            territories = inputs.progressionState.territoryOverlays,
            journeyTrails = inputs.journeyTrails,
            currentTerritoryName = territoryLabel,
            progress = inputs.progressionState.progression.toExploreProgressUiModel(
                currentTerritoryId = currentTerritory?.id,
                currentTerritoryFallbackClaimCount = currentTerritory?.claimDiscoveryCount ?: 0,
            ),
            discoveredLocationIds = inputs.progressionState.discoveredLocationIds,
            selectedStopId = inputs.local.selectedStopId,
            filteredItems = inputs.local.filteredItems,
            mapItems = mapItems,
        )
    }

    companion object {
        const val DefaultSearchRadiusMeters = 800
        private const val NearbyReloadDistanceMeters = 100
        private const val StopTimeoutMillis = 5_000L
    }
}

private fun Flow<ExploreUiInputs>.mapWithMemoizedMapItems(
    build: (ExploreUiInputs, List<TransitMapItem>) -> ExploreUiState,
): Flow<ExploreUiState> = flow {
    var cache = CachedMapItems()
    collect { inputs ->
        cache = cache.resolve(
            nextFilteredItems = inputs.local.filteredItems,
            nextDiscoveredIds = inputs.progressionState.discoveredLocationIds,
        )
        emit(build(inputs, cache.mapItems))
    }
}
