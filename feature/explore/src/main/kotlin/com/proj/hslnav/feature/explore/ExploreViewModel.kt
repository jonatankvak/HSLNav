package com.proj.hslnav.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.common.coroutines.IoDispatcher
import com.proj.hslnav.core.common.coroutines.StickyContent
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.isInSamePhaseAs
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.data.ongoing.passedStops
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.maps.JourneyTrail
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryProgress
import com.proj.hslnav.core.model.TransitMode
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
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

    data class Answer(val question: VehicleQuestion, val choice: VehicleChoice) : OngoingJourneyAction

    data object DismissEnded : OngoingJourneyAction

    data object RequirePreciseLocation : OngoingJourneyAction

    data object DismissStartNotice : OngoingJourneyAction
}

private data class ExploreControls(
    val recenterRequest: Int = 0,
    val startJourneyError: Boolean = false,
    val preciseLocationNeededForStart: Boolean = false,
)

private data class ExploreProgressionState(
    val progression: PlayerProgression,
    val territoryOverlays: List<TerritoryOverlay>,
    val discoveredLocationIds: Set<String>,
)

private data class ExploreUiInputs(
    val area: ExploreArea,
    val progressionState: ExploreProgressionState,
    val ongoingJourney: OngoingJourney?,
    val controls: ExploreControls,
)

/** Each source keeps its last value while nobody collects it. */
private class ExploreUiSources(
    private val area: StateFlow<ExploreArea>,
    private val progressionState: StateFlow<ExploreProgressionState>,
    private val controls: StateFlow<ExploreControls>,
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
            ) { area, progression, ongoing, controls ->
                ExploreUiInputs(area, progression, ongoing, controls)
            }
        } else {
            // The path grows all the time, and nobody sees it now.
            ongoingJourney.distinctUntilChanged { old, new -> old.isInSamePhaseAs(new) }.map(::lastInputs)
        }
    }

    fun lastInputs(ongoingJourney: OngoingJourney?) = ExploreUiInputs(
        area = area.value,
        progressionState = progressionState.value,
        ongoingJourney = ongoingJourney,
        controls = controls.value,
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
    private val modeStopCatalogRepository: ModeStopCatalogRepository,
    private val locationRepository: LocationRepository,
    private val dispatchers: ExploreDispatchers,
    private val ongoingJourneyRepository: OngoingJourneyRepository,
) : ViewModel() {
    private val controls = MutableStateFlow(ExploreControls())
    private val areaFeed = ExploreAreaFeed(
        scope = viewModelScope,
        locationRepository = locationRepository,
        nearbyTransitRepository = nearbyTransitRepository,
        territoryRepository = territoryRepository,
        dispatchers = dispatchers,
    )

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

    private val sources = ExploreUiSources(
        area = areaFeed.area,
        progressionState = progressionState,
        controls = controls,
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
                .flowOn(dispatchers.computation)
                .collect { mutableUiState.value = it }
        }
        viewModelScope.launch {
            withContext(dispatchers.io) {
                modeStopCatalogRepository.refreshAllModeStopCatalogs(forceRefresh = false)
            }
        }
    }

    fun onRefreshLocation() {
        locationRepository.refresh()
        if (locationRepository.hasPrecisePermission()) {
            controls.update { it.copy(preciseLocationNeededForStart = false) }
        }
    }

    fun hasPreciseLocationPermission(): Boolean = locationRepository.hasPrecisePermission()

    internal fun onOngoingJourneyAction(action: OngoingJourneyAction) {
        when (action) {
            OngoingJourneyAction.Start -> startLiveJourney()
            OngoingJourneyAction.Finish -> viewModelScope.launch { ongoingJourneyRepository.finish() }
            is OngoingJourneyAction.Answer -> viewModelScope.launch {
                ongoingJourneyRepository.answer(action.question.rideStartedAtEpochMillis, action.choice)
            }
            OngoingJourneyAction.DismissEnded -> {
                areaFeed.selectStop(null)
                viewModelScope.launch { ongoingJourneyRepository.dismiss() }
            }
            OngoingJourneyAction.RequirePreciseLocation -> controls.update {
                it.copy(preciseLocationNeededForStart = true)
            }
            OngoingJourneyAction.DismissStartNotice -> controls.update {
                it.copy(preciseLocationNeededForStart = false, startJourneyError = false)
            }
        }
    }

    private fun startLiveJourney() {
        if (!locationRepository.hasPrecisePermission()) {
            controls.update { it.copy(preciseLocationNeededForStart = true, startJourneyError = false) }
            return
        }
        areaFeed.selectStop(null)
        controls.update { it.copy(preciseLocationNeededForStart = false, startJourneyError = false) }
        viewModelScope.launch {
            if (ongoingJourneyRepository.start().isFailure) {
                controls.update { it.copy(startJourneyError = true) }
            }
        }
    }

    fun onSelectModeFilter(mode: TransitMode?) {
        areaFeed.selectMode(mode)
    }

    fun onSelectStop(stopId: String?) {
        if (ongoingJourneyRepository.state.value.journeyOrNull != null && stopId != null) return
        areaFeed.selectStop(stopId)
    }

    fun onRecenterMap() {
        controls.update { it.copy(recenterRequest = it.recenterRequest + 1) }
    }

    fun onRetry() {
        areaFeed.retry()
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
    discoveredLocationIds = toDiscoveredLocationIds(),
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
        discoveredLocationIds = progressionState.discoveredLocationIds,
        passedStops = ongoingJourney?.passedStops().orEmpty(),
    ),
    selectedStopId = area.selectedStopId,
    ongoingJourney = ongoingJourney,
    startJourneyError = controls.startJourneyError,
    preciseLocationNeededForStart = controls.preciseLocationNeededForStart,
)

private fun ExploreLocation.toCurrentTerritory(progression: PlayerProgression): ExploreCurrentTerritory {
    val progress = progression.territoryProgress.firstOrNull { it.territory.id == territory?.id }
    return ExploreCurrentTerritory(
        name = territory?.name ?: if (userPosition == null) {
            ExploreUiState.DefaultTerritoryName
        } else {
            ExploreUiState.HslServiceAreaFallbackName
        },
        discoveredCount = progress?.discoveredCount ?: 0,
        claimCount = progress?.claimCount ?: territory?.claimDiscoveryCount ?: 0,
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
