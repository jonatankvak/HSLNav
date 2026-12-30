package com.proj.hslnav.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.common.coroutines.IoDispatcher
import com.proj.hslnav.core.common.coroutines.StickyContent
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.data.privacy.DiagnosticsConsent
import com.proj.hslnav.core.data.privacy.DiagnosticsConsentRepository
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ExploreDispatchers @Inject constructor(
    @param:DefaultDispatcher val computation: CoroutineDispatcher,
    @param:IoDispatcher val io: CoroutineDispatcher,
)

internal sealed interface OngoingJourneyAction {
    data object Start : OngoingJourneyAction

    data object Finish : OngoingJourneyAction

    data class Answer(val question: VehicleQuestion, val vehicleIds: List<LiveVehicleId>) : OngoingJourneyAction

    data object DismissEnded : OngoingJourneyAction

    data object RequirePreciseLocation : OngoingJourneyAction

    data object DismissStartNotice : OngoingJourneyAction
}

private data class ExploreLocalState(
    val nearbyTransitState: NearbyTransitUiState = NearbyTransitUiState.Loading,
    val groupedNearbyItems: List<NearbyTransitItem> = emptyList(),
    val selectedModeFilter: TransitMode? = null,
    val filteredItems: List<NearbyTransitItem> = emptyList(),
    val selectedStopId: String? = null,
    val recenterRequest: Int = 0,
    val startJourneyError: Boolean = false,
    val preciseLocationNeededForStart: Boolean = false,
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
    val ongoingJourney: OngoingJourney?,
    val canMarkProblem: Boolean,
)

/** Each source keeps its last value while nobody collects it. */
private class ExploreUiSources(
    private val local: StateFlow<ExploreLocalState>,
    private val locationState: StateFlow<LocationState>,
    private val progressionState: StateFlow<ExploreProgressionState>,
    private val canMarkProblem: StateFlow<Boolean>,
) {
    /**
     * Follows every source while Explore is shown. While it is not, only the **Ongoing Journey** is followed: it can
     * end and be dismissed on another screen, and coming back must not first show the old one. Location updates stay
     * off.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeInputs(
        ongoingJourney: Flow<OngoingJourney?>,
        isShown: Flow<Boolean>,
    ): Flow<ExploreUiInputs> = isShown.flatMapLatest { shown ->
        if (shown) {
            combine(local, locationState, progressionState, ongoingJourney, canMarkProblem, ::ExploreUiInputs)
        } else {
            // The path grows all the time, and nobody sees it now.
            ongoingJourney.distinctUntilChangedBy { it?.id to it?.phase }.map(::lastInputs)
        }
    }

    fun lastInputs(ongoingJourney: OngoingJourney?) = ExploreUiInputs(
        local = local.value,
        locationState = locationState.value,
        progressionState = progressionState.value,
        ongoingJourney = ongoingJourney,
        canMarkProblem = canMarkProblem.value,
    )
}

private data class CachedMapItems(
    val filteredItems: List<NearbyTransitItem> = emptyList(),
    val discoveredLocationIds: Set<String> = emptySet(),
    val ongoingRides: List<MatchedRide> = emptyList(),
    val mapItems: List<TransitMapItem> = emptyList(),
) {
    fun resolve(
        nextFilteredItems: List<NearbyTransitItem>,
        nextDiscoveredIds: Set<String>,
        nextOngoingJourney: OngoingJourney?,
    ): CachedMapItems {
        val nextRides = nextOngoingJourney?.rides.orEmpty()
        return if (
            filteredItems === nextFilteredItems &&
            discoveredLocationIds === nextDiscoveredIds &&
            ongoingRides == nextRides
        ) {
            this
        } else {
            CachedMapItems(
                filteredItems = nextFilteredItems,
                discoveredLocationIds = nextDiscoveredIds,
                ongoingRides = nextRides,
                mapItems = nextFilteredItems.toGroupedExploreMapItems(
                    discoveredLocationIds = nextDiscoveredIds,
                    ongoingJourney = nextOngoingJourney,
                ),
            )
        }
    }
}

private val logger = Logger.getLogger("ExploreViewModel")

private fun logStreamFailure(stream: String, error: Throwable) {
    logger.log(Level.WARNING, "Explore $stream stream failed; keeping the last known value", error)
}

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val nearbyTransitRepository: NearbyTransitRepository,
    private val territoryRepository: TerritoryRepository,
    private val progressionRepository: ProgressionRepository,
    private val modeStopCatalogRepository: ModeStopCatalogRepository,
    private val locationRepository: LocationRepository,
    private val locationResolver: ExploreLocationResolver,
    private val dispatchers: ExploreDispatchers,
    private val ongoingJourneyRepository: OngoingJourneyRepository,
    private val diagnostics: Diagnostics,
    diagnosticsConsentRepository: DiagnosticsConsentRepository,
) : ViewModel() {
    private val localState = MutableStateFlow(ExploreLocalState())
    private var loadJob: Job? = null
    private var nearbyTransitPosition = HelsinkiCenter
    private var nearbyTransitHasUserFix = false
    private var loadedStopsPosition = HelsinkiCenter

    // Each input keeps its last good value while Explore is unsubscribed, so returning to the
    // screen never replaces a player's progress with the new-player placeholder.
    private val progressionState: StateFlow<ExploreProgressionState> = StickyContent(
        scope = viewModelScope,
        initialValue = NoProgressYet,
        stopTimeoutMillis = 0L,
        onFailure = { error -> logStreamFailure("progression", error) },
        load = { lastProgression ->
            progressionRepository.observeProgression()
                .map { progression ->
                    withContext(dispatchers.computation) {
                        progression.toProgressionState(territoryRepository.getTerritories())
                    }
                }
                .onStart {
                    // Show the unclaimed territories while the saved progress is still loading.
                    if (lastProgression == null) {
                        emit(
                            withContext(dispatchers.computation) {
                                newPlayerProgressionState(territoryRepository.getTerritories())
                            },
                        )
                    }
                }
        },
    ).state

    // Collecting again starts with Locating, so keep the last fix until a new one arrives.
    private val locationState: StateFlow<LocationState> = StickyContent<LocationState>(
        scope = viewModelScope,
        initialValue = LocationState.Locating,
        stopTimeoutMillis = 0L,
        onFailure = { error -> logStreamFailure("location", error) },
        load = { lastLocation ->
            locationRepository.observeLocation()
                .dropWhile { it == LocationState.Locating && lastLocation is LocationState.Fix }
                .onEach(::updateNearbyTransitPosition)
        },
    ).state

    // A marked problem is only useful when the report is sent.
    private val canMarkProblem: StateFlow<Boolean> =
        diagnosticsConsentRepository.consent
            .map { it is DiagnosticsConsent.Granted }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    private val sources = ExploreUiSources(
        local = localState,
        locationState = locationState,
        progressionState = progressionState,
        canMarkProblem = canMarkProblem,
    )
    private val mutableUiState = MutableStateFlow(
        buildExploreUiState(
            inputs = sources.lastInputs(ongoingJourneyRepository.state.value.journeyOrNull),
            mapItems = emptyList(),
            userPosition = null,
            currentTerritory = null,
        ),
    )
    val uiState: StateFlow<ExploreUiState> = mutableUiState.asStateFlow()

    init {
        viewModelScope.launch {
            sources.observeInputs(
                ongoingJourney = ongoingJourneyRepository.state.map { it.journeyOrNull },
                isShown = SharingStarted.WhileSubscribed(StopTimeoutMillis)
                    .command(mutableUiState.subscriptionCount)
                    .map { it == SharingCommand.START }
                    .onStart { if (mutableUiState.subscriptionCount.value == 0) emit(false) },
            )
                .mapWithMemoizedMapItems { inputs, mapItems ->
                    val userPosition = locationResolver.resolve(inputs.locationState)
                    buildExploreUiState(
                        inputs = inputs,
                        mapItems = mapItems,
                        userPosition = userPosition,
                        currentTerritory = territoryRepository.findTerritory(userPosition ?: HelsinkiCenter),
                    )
                }
                .flowOn(dispatchers.computation)
                .collect { mutableUiState.value = it }
        }
        viewModelScope.launch {
            withContext(dispatchers.io) {
                modeStopCatalogRepository.refreshAllModeStopCatalogs(forceRefresh = false)
            }
        }
        loadNearbyTransit(forceRefresh = false)
    }

    fun onRefreshLocation() {
        locationRepository.refresh()
        if (locationRepository.hasPrecisePermission()) {
            localState.update { it.copy(preciseLocationNeededForStart = false) }
        }
    }

    fun hasPreciseLocationPermission(): Boolean = locationRepository.hasPrecisePermission()

    internal fun onOngoingJourneyAction(action: OngoingJourneyAction) {
        when (action) {
            OngoingJourneyAction.Start -> startLiveJourney()
            OngoingJourneyAction.Finish -> viewModelScope.launch { ongoingJourneyRepository.finish() }
            is OngoingJourneyAction.Answer -> viewModelScope.launch {
                ongoingJourneyRepository.answer(action.question.rideStartedAtEpochMillis, action.vehicleIds)
            }
            OngoingJourneyAction.DismissEnded -> {
                localState.update { it.copy(selectedStopId = null) }
                viewModelScope.launch { ongoingJourneyRepository.dismiss() }
            }
            OngoingJourneyAction.RequirePreciseLocation -> localState.update {
                it.copy(preciseLocationNeededForStart = true)
            }
            OngoingJourneyAction.DismissStartNotice -> localState.update {
                it.copy(preciseLocationNeededForStart = false, startJourneyError = false)
            }
        }
    }

    private fun startLiveJourney() {
        if (!locationRepository.hasPrecisePermission()) {
            localState.update { it.copy(preciseLocationNeededForStart = true, startJourneyError = false) }
            return
        }
        localState.update {
            it.copy(
                preciseLocationNeededForStart = false,
                startJourneyError = false,
                selectedStopId = null,
            )
        }
        viewModelScope.launch {
            if (ongoingJourneyRepository.start().isFailure) {
                localState.update { it.copy(startJourneyError = true) }
            }
        }
    }

    fun onSelectModeFilter(mode: TransitMode?) {
        localState.update { current -> current.withModeFilter(mode) }
    }

    fun onSelectStop(stopId: String?) {
        if (ongoingJourneyRepository.state.value.journeyOrNull != null && stopId != null) return
        localState.update { it.copy(selectedStopId = stopId) }
    }

    fun onRecenterMap() {
        localState.update { it.copy(recenterRequest = it.recenterRequest + 1) }
    }

    fun onMarkProblem() {
        val ongoing = ongoingJourneyRepository.state.value.journeyOrNull
        diagnostics.log(DiagnosticEvent.ProblemMarked(ongoing?.id, ongoing?.phase?.name))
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

    private suspend fun updateNearbyTransitPosition(locationState: LocationState) {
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

    companion object {
        const val DefaultSearchRadiusMeters = 800
        private const val NearbyReloadDistanceMeters = 100
        private const val StopTimeoutMillis = 5_000L
    }
}

/** Shown until the bundled territories are read. */
private val NoProgressYet = newPlayerProgressionState(territories = emptyList())

private fun newPlayerProgressionState(territories: List<Territory>): ExploreProgressionState =
    ProgressionEngine.derive(
        journeys = emptyList(),
        territories = territories,
        modeStopCatalogs = emptyList(),
    ).toProgressionState(territories)

private fun PlayerProgression.toProgressionState(territories: List<Territory>) = ExploreProgressionState(
    progression = this,
    territoryOverlays = territoryProgress
        .map(TerritoryProgress::toExploreTerritoryOverlay)
        .ifEmpty { territories.map(Territory::toUnclaimedTerritoryOverlay) },
    discoveredLocationIds = toDiscoveredLocationIds(),
)

private fun buildExploreUiState(
    inputs: ExploreUiInputs,
    mapItems: List<TransitMapItem>,
    userPosition: GeoPoint?,
    currentTerritory: Territory?,
): ExploreUiState {
    val territoryLabel = currentTerritory?.name
        ?: if (userPosition == null) {
            ExploreUiState.DefaultTerritoryName
        } else {
            ExploreUiState.HslServiceAreaFallbackName
        }
    val activeTrail = inputs.ongoingJourney.toActiveJourneyTrail()
    return ExploreUiState(
        nearbyTransitState = inputs.local.nearbyTransitState,
        selectedModeFilter = inputs.local.selectedModeFilter,
        userPosition = userPosition,
        locationState = inputs.locationState,
        recenterRequest = inputs.local.recenterRequest,
        territories = inputs.progressionState.territoryOverlays,
        activeJourneyTrail = activeTrail,
        currentTerritoryName = territoryLabel,
        progress = inputs.progressionState.progression.toExploreProgressUiModel(
            currentTerritoryId = currentTerritory?.id,
            currentTerritoryFallbackClaimCount = currentTerritory?.claimDiscoveryCount ?: 0,
        ),
        discoveredLocationIds = inputs.progressionState.discoveredLocationIds,
        selectedStopId = inputs.local.selectedStopId,
        filteredItems = inputs.local.filteredItems,
        ongoingJourney = inputs.ongoingJourney,
        startJourneyError = inputs.local.startJourneyError,
        preciseLocationNeededForStart = inputs.local.preciseLocationNeededForStart,
        canMarkProblem = inputs.canMarkProblem,
        mapItems = mapItems,
    )
}

private fun Flow<ExploreUiInputs>.mapWithMemoizedMapItems(
    build: suspend (ExploreUiInputs, List<TransitMapItem>) -> ExploreUiState,
): Flow<ExploreUiState> = flow {
    var cache = CachedMapItems()
    collect { inputs ->
        cache = cache.resolve(
            nextFilteredItems = inputs.local.filteredItems,
            nextDiscoveredIds = inputs.progressionState.discoveredLocationIds,
            nextOngoingJourney = inputs.ongoingJourney,
        )
        emit(build(inputs, cache.mapItems))
    }
}
