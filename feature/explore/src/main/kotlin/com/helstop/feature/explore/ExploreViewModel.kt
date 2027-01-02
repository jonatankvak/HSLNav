package com.helstop.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.helstop.core.common.coroutines.DefaultDispatcher
import com.helstop.core.common.coroutines.StickyContent
import com.helstop.core.data.nearby.NearbyTransitRepository
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyRepository
import com.helstop.core.data.ongoing.PhoneFullException
import com.helstop.core.data.ongoing.isInSamePhaseAs
import com.helstop.core.data.ongoing.journeyOrNull
import com.helstop.core.data.ongoing.passedStops
import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.data.territory.TerritoryRepository
import com.helstop.core.location.LocationRepository
import com.helstop.core.maps.JourneyTrail
import com.helstop.core.maps.TerritoryOverlay
import com.helstop.core.maps.TerritoryOverlayStatus
import com.helstop.core.maps.TransitMapItem
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.JourneyReveal
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.Territory
import com.helstop.core.model.TerritoryProgress
import com.helstop.core.model.VehicleTripStop
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ExploreControls(
    val recenterRequest: Int = 0,
    val startNotice: ExploreNotice? = null,
)

private sealed interface RewardLoadState {
    val journeyId: String

    data class Loading(override val journeyId: String) : RewardLoadState

    data class Loaded(override val journeyId: String, val reveal: JourneyReveal) : RewardLoadState

    data class Failed(override val journeyId: String) : RewardLoadState
}

private data class ExploreProgressionState(
    val progression: PlayerProgression,
    val territoryOverlays: List<TerritoryOverlay>,
    val discoveryTimes: Map<String, Long>,
)

private data class ExploreUiInputs(
    val area: ExploreArea,
    val progressionState: ExploreProgressionState,
    val ongoingJourney: OngoingJourney?,
    val controls: ExploreControls,
    val rewardLoad: RewardLoadState?,
)

/** Each source keeps its last value while nobody collects it. */
private class ExploreUiSources(
    private val area: StateFlow<ExploreArea>,
    private val progressionState: StateFlow<ExploreProgressionState>,
    private val controls: StateFlow<ExploreControls>,
    private val rewardLoad: StateFlow<RewardLoadState?>,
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
            combine(
                area,
                progressionState,
                ongoingJourney,
                controls,
                rewardLoad,
            ) { area, progression, ongoing, controls, rewards ->
                ExploreUiInputs(area, progression, ongoing, controls, rewards)
            }
        } else {
            // The path grows all the time, and nobody sees it now.
            combine(
                ongoingJourney.distinctUntilChanged { old, new -> old.isInSamePhaseAs(new) },
                rewardLoad,
                ::lastInputs,
            )
        }
    }

    fun lastInputs(ongoingJourney: OngoingJourney?, rewardLoad: RewardLoadState? = this.rewardLoad.value) =
        ExploreUiInputs(
            area = area.value,
            progressionState = progressionState.value,
            ongoingJourney = ongoingJourney,
            controls = controls.value,
            rewardLoad = rewardLoad,
        )
}

private val logger = Logger.getLogger("ExploreViewModel")

internal fun logStreamFailure(stream: String, error: Throwable) {
    logger.log(Level.WARNING, "Explore $stream stream failed; keeping the last known value", error)
}

@HiltViewModel
class ExploreViewModel @Inject constructor(
    nearbyTransitRepository: NearbyTransitRepository,
    private val territoryRepository: TerritoryRepository,
    private val progressionRepository: ProgressionRepository,
    private val locationRepository: LocationRepository,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    private val ongoingJourneyRepository: OngoingJourneyRepository,
) : ViewModel() {
    private val controls = MutableStateFlow(ExploreControls())
    private val rewardRetryCount = MutableStateFlow(0)
    private val areaFeed = ExploreAreaFeed(
        scope = viewModelScope,
        locationRepository = locationRepository,
        nearbyTransitRepository = nearbyTransitRepository,
        territoryRepository = territoryRepository,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rewardLoad: StateFlow<RewardLoadState?> = combine(
        ongoingJourneyRepository.state
            .map { (it.journeyOrNull?.phase as? OngoingJourneyPhase.Ended.Accepted)?.journeyId }
            .distinctUntilChanged(),
        rewardRetryCount,
        ::Pair,
    ).flatMapLatest { (journeyId, _) ->
        if (journeyId == null) {
            flowOf(null)
        } else {
            loadJourneyRewards(journeyId)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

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
                    withContext(dispatcher) {
                        progression.toProgressionState(territoryRepository.getTerritories())
                    }
                }
                .onStart {
                    // Show the unclaimed territories while the saved progress is still loading.
                    if (lastProgression == null) {
                        emit(
                            withContext(dispatcher) {
                                newPlayerProgressionState(territoryRepository.getTerritories())
                            },
                        )
                    }
                }
        },
    ).state

    private val sources = ExploreUiSources(
        area = areaFeed.area,
        progressionState = progressionState,
        controls = controls,
        rewardLoad = rewardLoad,
    )
    private val mutableUiState = MutableStateFlow(
        sources.lastInputs(ongoingJourneyRepository.state.value.journeyOrNull)
            .toUiState(previousStops = ExploreStops()),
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
                .scan(mutableUiState.value) { previous, inputs ->
                    inputs.toUiState(previousStops = previous.stops)
                }
                .flowOn(dispatcher)
                .collect { mutableUiState.value = it }
        }
    }

    fun onRefreshLocation() {
        locationRepository.refresh()
        if (locationRepository.hasPrecisePermission()) {
            controls.update {
                if (it.startNotice == ExploreNotice.PRECISE_LOCATION_NEEDED) it.copy(startNotice = null) else it
            }
        }
    }

    fun onAction(action: ExploreEvent.Action) {
        when (action) {
            is ExploreEvent.SelectModeFilter -> areaFeed.selectMode(action.mode)
            is ExploreEvent.SelectStop -> selectStop(action.stopId)
            ExploreEvent.RecenterMap -> controls.update { it.copy(recenterRequest = it.recenterRequest + 1) }
            ExploreEvent.Retry -> areaFeed.retry()
            ExploreEvent.DismissStartNotice -> controls.update { it.copy(startNotice = null) }
            ExploreEvent.DismissRewards -> viewModelScope.launch { ongoingJourneyRepository.dismiss() }
            ExploreEvent.RetryRewards -> rewardRetryCount.update { it + 1 }
        }
    }

    // Any failure loading rewards falls back to the recoverable "Could not show" panel state.
    @Suppress("TooGenericExceptionCaught")
    private fun loadJourneyRewards(journeyId: String): Flow<RewardLoadState> = flow {
        emit(RewardLoadState.Loading(journeyId))
        val reveal = try {
            withContext(dispatcher) { progressionRepository.getJourneyReveal(journeyId) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            logger.log(Level.WARNING, "Could not load journey rewards", error)
            null
        }
        emit(if (reveal != null) RewardLoadState.Loaded(journeyId, reveal) else RewardLoadState.Failed(journeyId))
    }

    fun onRequirePreciseLocation() = answerStart(ExploreNotice.PRECISE_LOCATION_NEEDED)

    fun onStartJourney() {
        if (!locationRepository.hasPrecisePermission()) {
            onRequirePreciseLocation()
            return
        }
        answerStart(null)
        viewModelScope.launch {
            ongoingJourneyRepository.start().onFailure { failure ->
                answerStart(
                    if (failure is PhoneFullException) ExploreNotice.PHONE_FULL else ExploreNotice.START_FAILED,
                )
            }
        }
    }

    /** A selected stop would cover the notice, and the tap would seem to do nothing. */
    private fun answerStart(notice: ExploreNotice?) {
        areaFeed.selectStop(null)
        controls.update { it.copy(startNotice = notice) }
    }

    private fun selectStop(stopId: String?) {
        if (ongoingJourneyRepository.state.value.journeyOrNull != null && stopId != null) return
        areaFeed.selectStop(stopId)
    }

    private companion object {
        const val StopTimeoutMillis = 5_000L
    }
}

/** Shown until the bundled territories are read. */
private val NoProgressYet = NewPlayerProgression.toProgressionState(territories = emptyList())

private fun newPlayerProgressionState(territories: List<Territory>): ExploreProgressionState =
    ProgressionEngine.derive(
        journeys = emptyList(),
        territories = territories,
        modeStopCatalogs = emptyList(),
    ).toProgressionState(territories)

private fun PlayerProgression.toProgressionState(territories: List<Territory>) = ExploreProgressionState(
    progression = this,
    territoryOverlays = territoryProgress
        .map(TerritoryProgress::toTerritoryOverlay)
        .ifEmpty { territories.map(Territory::toUnclaimedTerritoryOverlay) },
    discoveryTimes = toDiscoveryTimes(),
)

private fun ExploreUiInputs.toUiState(previousStops: ExploreStops) = ExploreUiState(
    nearbyTransitState = area.nearbyTransitState,
    selectedModeFilter = area.modeFilter,
    userPosition = area.location.userPosition,
    locationState = area.location.state,
    recenterRequest = controls.recenterRequest,
    territories = progressionState.territoryOverlays,
    activeJourneyTrail = ongoingJourney.toActiveJourneyTrail(),
    currentTerritory = area.location.toCurrentTerritory(progressionState.progression),
    progression = progressionState.progression,
    stops = previousStops.updated(
        visibleItems = area.visibleItems,
        discoveryTimes = progressionState.discoveryTimes,
        passedStops = ongoingJourney?.passedStops().orEmpty(),
    ),
    selectedStopId = area.selectedStopId,
    ongoingJourney = ongoingJourney,
    rewards = toRewardsUiState(),
    startNotice = controls.startNotice,
)

private fun ExploreUiInputs.toRewardsUiState(): ExploreRewardsUiState? {
    val accepted = ongoingJourney?.phase as? OngoingJourneyPhase.Ended.Accepted ?: return null
    val loaded = rewardLoad?.takeIf { it.journeyId == accepted.journeyId }
    return when (loaded) {
        is RewardLoadState.Loaded -> buildExploreRewardsReady(
            reveal = loaded.reveal,
            rejectedRides = accepted.rejected,
            progression = progressionState.progression,
            territoryOverlays = progressionState.territoryOverlays,
        )

        is RewardLoadState.Failed -> ExploreRewardsUiState.Error(
            journeyId = accepted.journeyId,
            path = ongoingJourney.toActiveJourneyTrail(),
            passedStops = ongoingJourney.passedStops().map(VehicleTripStop::toKnownMapItem),
        )

        is RewardLoadState.Loading, null -> ExploreRewardsUiState.Loading(
            journeyId = accepted.journeyId,
            path = ongoingJourney.toActiveJourneyTrail(),
            passedStops = ongoingJourney.passedStops().map(VehicleTripStop::toKnownMapItem),
        )
    }
}

private fun VehicleTripStop.toKnownMapItem(): TransitMapItem {
    val target = parentStation ?: location
    return TransitMapItem(
        id = target.id,
        name = target.name,
        position = target.position,
        kind = target.kind,
        modes = target.modes,
        discovered = true,
        newlyDiscovered = false,
    )
}

private fun ExploreLocation.toCurrentTerritory(progression: PlayerProgression): ExploreCurrentTerritory {
    val progress = progression.territoryProgress.firstOrNull { it.territory.id == territory?.id }
    val claimCount = progress?.claimCount ?: territory?.claimDiscoveryCount ?: 0
    return ExploreCurrentTerritory(
        name = territory?.name ?: if (userPosition == null) {
            ExploreUiState.DefaultTerritoryName
        } else {
            ExploreUiState.HslServiceAreaFallbackName
        },
        discoveredCount = (progress?.discoveredCount ?: 0).coerceAtMost(claimCount),
        milestoneCount = progress?.targetCount ?: territory?.targetDiscoveryCount ?: 0,
        claimCount = claimCount,
    )
}

private fun OngoingJourney?.toActiveJourneyTrail(): JourneyTrail? =
    this?.takeIf { it.path.size >= 2 }?.let { journey ->
        JourneyTrail(
            id = "ongoing-${journey.id}",
            points = journey.path.map(JourneyPathPoint::position),
        )
    }

private fun TerritoryProgress.toTerritoryOverlay(): TerritoryOverlay = TerritoryOverlay(
    id = territory.id,
    name = territory.name,
    rings = territory.polygons.map { it.exteriorRing },
    status = when {
        isClaimed -> TerritoryOverlayStatus.CLAIMED
        discoveredCount > 0 -> TerritoryOverlayStatus.IN_PROGRESS
        else -> TerritoryOverlayStatus.UNCLAIMED
    },
)

private fun Territory.toUnclaimedTerritoryOverlay(): TerritoryOverlay = TerritoryOverlay(
    id = id,
    name = name,
    rings = polygons.map { it.exteriorRing },
    status = TerritoryOverlayStatus.UNCLAIMED,
)
