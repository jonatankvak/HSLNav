package com.proj.hslnav.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecorderStatus
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.maps.JourneyTrail
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.Journey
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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

internal sealed interface OngoingJourneyAction {
    data object Start : OngoingJourneyAction

    data object Finish : OngoingJourneyAction

    data class Answer(val question: VehicleQuestion, val vehicleId: LiveVehicleId?) : OngoingJourneyAction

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

private data class ExploreFieldRecorderState(
    val isActive: Boolean = false,
    val stoppedReason: String? = null,
    val lastMarkEpochMillis: Long? = null,
)

private fun FieldRecorderStatus.toExploreState() = ExploreFieldRecorderState(
    isActive = isEnabled && isRecording,
    stoppedReason = stoppedReason,
    lastMarkEpochMillis = lastMarkEpochMillis,
)

private data class ExploreUiInputs(
    val local: ExploreLocalState,
    val locationState: LocationState,
    val progressionState: ExploreProgressionState,
    val journeyTrails: List<JourneyTrail>,
    val ongoingJourney: OngoingJourney?,
    val fieldRecorder: ExploreFieldRecorderState = ExploreFieldRecorderState(),
)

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
class ExploreViewModel internal constructor(
    private val nearbyTransitRepository: NearbyTransitRepository,
    private val territoryRepository: TerritoryRepository,
    private val progressionRepository: ProgressionRepository,
    private val journeyRepository: JourneyRepository,
    private val modeStopCatalogRepository: ModeStopCatalogRepository,
    private val locationRepository: LocationRepository,
    private val locationResolver: ExploreLocationResolver,
    private val dispatchers: ExploreDispatchers,
    private val ongoingJourneyRepository: OngoingJourneyRepository = IdleOngoingJourneyRepository,
    private val fieldRecorder: FieldRecorder = NoOpFieldRecorder,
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
        ongoingJourneyRepository: OngoingJourneyRepository,
        fieldRecorder: FieldRecorder,
    ) : this(
        nearbyTransitRepository = nearbyTransitRepository,
        territoryRepository = territoryRepository,
        progressionRepository = progressionRepository,
        journeyRepository = journeyRepository,
        modeStopCatalogRepository = modeStopCatalogRepository,
        locationRepository = locationRepository,
        locationResolver = locationResolver,
        dispatchers = ExploreDispatchers(),
        ongoingJourneyRepository = ongoingJourneyRepository,
        fieldRecorder = fieldRecorder,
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
            .map { it.toProgressionState(territoryRepository) }
            .catch { error -> logStreamFailure("progression", error) }
            .flowOn(dispatchers.computation)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(),
                initialProgressionState(territoryRepository),
            )

    private val journeyTrails: StateFlow<List<JourneyTrail>> =
        journeyRepository.observeJourneys()
            .map(List<Journey>::toExploreJourneyTrails)
            .catch { error -> logStreamFailure("journeys", error) }
            .flowOn(dispatchers.computation)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    // Collecting again starts with Locating, so keep the last fix until a new one arrives.
    private val locationState: StateFlow<LocationState> =
        locationRepository.observeLocation()
            .filterNot { it == LocationState.Locating && locationState.value is LocationState.Fix }
            .onEach(::updateNearbyTransitPosition)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), LocationState.Locating)

    private val ongoingJourney: StateFlow<OngoingJourney?> =
        ongoingJourneyRepository.state
            .map { it.journeyOrNull }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(),
                ongoingJourneyRepository.state.value.journeyOrNull,
            )

    private val fieldRecorderState: Flow<ExploreFieldRecorderState> = fieldRecorder.status
        .map(FieldRecorderStatus::toExploreState)
        .distinctUntilChanged()

    val uiState: StateFlow<ExploreUiState> =
        combine(
            combine(localState, fieldRecorderState, ::Pair),
            locationState,
            progressionState,
            journeyTrails,
            ongoingJourney,
        ) { (local, recorder), location, progression, trails, ongoing ->
            ExploreUiInputs(local, location, progression, trails, ongoing, recorder)
        }
            .mapWithMemoizedMapItems { inputs, mapItems ->
                buildExploreUiState(inputs, mapItems, locationResolver, territoryRepository)
            }
            .flowOn(dispatchers.computation)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(StopTimeoutMillis),
                initialValue = buildExploreUiState(
                    inputs = ExploreUiInputs(
                        local = localState.value,
                        locationState = locationState.value,
                        progressionState = progressionState.value,
                        journeyTrails = journeyTrails.value,
                        ongoingJourney = ongoingJourney.value,
                        fieldRecorder = fieldRecorder.status.value.toExploreState(),
                    ),
                    mapItems = emptyList(),
                    locationResolver = locationResolver,
                    territoryRepository = territoryRepository,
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
                ongoingJourneyRepository.answer(action.question, action.vehicleId)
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
        if (ongoingJourney.value != null && stopId != null) return
        localState.update { it.copy(selectedStopId = stopId) }
    }

    fun onRecenterMap() {
        localState.update { it.copy(recenterRequest = it.recenterRequest + 1) }
    }

    fun onMarkProblem() {
        val ongoing = ongoingJourney.value
        fieldRecorder.markProblem(
            screen = "explore",
            ongoingJourneyId = ongoing?.id,
            ongoingPhase = ongoing?.phase?.name,
        )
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

    companion object {
        const val DefaultSearchRadiusMeters = 800
        private const val NearbyReloadDistanceMeters = 100
        private const val StopTimeoutMillis = 5_000L
    }
}

private fun initialProgressionState(
    territoryRepository: TerritoryRepository,
): ExploreProgressionState = ProgressionEngine.derive(
    journeys = emptyList(),
    territories = territoryRepository.getTerritories(),
    modeStopCatalogs = emptyList(),
).toProgressionState(territoryRepository)

private fun PlayerProgression.toProgressionState(
    territoryRepository: TerritoryRepository,
) = ExploreProgressionState(
    progression = this,
    territoryOverlays = territoryProgress
        .map(TerritoryProgress::toExploreTerritoryOverlay)
        .ifEmpty { territoryRepository.getTerritories().map(Territory::toUnclaimedTerritoryOverlay) },
    discoveredLocationIds = toDiscoveredLocationIds(),
)

private fun buildExploreUiState(
    inputs: ExploreUiInputs,
    mapItems: List<TransitMapItem>,
    locationResolver: ExploreLocationResolver,
    territoryRepository: TerritoryRepository,
): ExploreUiState {
    val userPosition = locationResolver.resolve(inputs.locationState)
    val currentTerritory = territoryRepository.findTerritory(userPosition ?: HelsinkiCenter)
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
        journeyTrails = inputs.journeyTrails,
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
        isFieldRecordingActive = inputs.fieldRecorder.isActive,
        fieldRecordingStoppedReason = inputs.fieldRecorder.stoppedReason,
        lastProblemMarkEpochMillis = inputs.fieldRecorder.lastMarkEpochMillis,
        mapItems = mapItems,
    )
}

private fun Flow<ExploreUiInputs>.mapWithMemoizedMapItems(
    build: (ExploreUiInputs, List<TransitMapItem>) -> ExploreUiState,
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

private object IdleOngoingJourneyRepository : OngoingJourneyRepository {
    override val state: StateFlow<OngoingJourneyState> = MutableStateFlow(OngoingJourneyState.None)
    override suspend fun start(): Result<Unit> = Result.success(Unit)
    override suspend fun finish() = Unit
    override suspend fun answer(question: VehicleQuestion, vehicleId: LiveVehicleId?) = Unit
    override suspend fun dismiss() = Unit
}
