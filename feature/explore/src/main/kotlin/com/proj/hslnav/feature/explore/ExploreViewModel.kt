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
import com.proj.hslnav.core.data.ongoing.passedStops
import com.proj.hslnav.core.data.privacy.DiagnosticsConsent
import com.proj.hslnav.core.data.privacy.DiagnosticsConsentRepository
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.model.LiveVehicleId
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
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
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
    val location: ExploreLocation,
    val progressionState: ExploreProgressionState,
    val ongoingJourney: OngoingJourney?,
    val controls: ExploreControls,
    val canMarkProblem: Boolean,
)

/** Each source keeps its last value while nobody collects it. */
private class ExploreUiSources(
    private val area: StateFlow<ExploreArea>,
    private val location: StateFlow<ExploreLocation>,
    private val progressionState: StateFlow<ExploreProgressionState>,
    private val controls: StateFlow<ExploreControls>,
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
            combine(
                area,
                location,
                progressionState,
                ongoingJourney,
                combine(controls, canMarkProblem, ::Pair),
            ) { area, location, progression, ongoing, (controls, canMarkProblem) ->
                ExploreUiInputs(area, location, progression, ongoing, controls, canMarkProblem)
            }
        } else {
            // The path grows all the time, and nobody sees it now.
            ongoingJourney.distinctUntilChangedBy { it?.id to it?.phase }.map(::lastInputs)
        }
    }

    fun lastInputs(ongoingJourney: OngoingJourney?) = ExploreUiInputs(
        area = area.value,
        location = location.value,
        progressionState = progressionState.value,
        ongoingJourney = ongoingJourney,
        controls = controls.value,
        canMarkProblem = canMarkProblem.value,
    )
}
private val logger = Logger.getLogger("ExploreViewModel")

private fun logStreamFailure(stream: String, error: Throwable) {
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
    private val diagnostics: Diagnostics,
    diagnosticsConsentRepository: DiagnosticsConsentRepository,
) : ViewModel() {
    private val controls = MutableStateFlow(ExploreControls())
    private val areaFeed = ExploreAreaFeed(viewModelScope, nearbyTransitRepository, territoryRepository, dispatchers)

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
    private val locationState: StateFlow<ExploreLocation> = StickyContent(
        scope = viewModelScope,
        initialValue = ExploreLocation(),
        stopTimeoutMillis = 0L,
        onFailure = { error -> logStreamFailure("location", error) },
        load = { lastLocation ->
            locationRepository.observeLocation()
                .dropWhile { it == LocationState.Locating && lastLocation?.state is LocationState.Fix }
                .map(areaFeed::moveTo)
        },
    ).state

    // A marked problem is only useful when the report is sent.
    private val canMarkProblem: StateFlow<Boolean> =
        diagnosticsConsentRepository.consent
            .map { it is DiagnosticsConsent.Granted }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    private val sources = ExploreUiSources(
        area = areaFeed.area,
        location = locationState,
        progressionState = progressionState,
        controls = controls,
        canMarkProblem = canMarkProblem,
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
        areaFeed.load(forceRefresh = false)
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
                ongoingJourneyRepository.answer(action.question.rideStartedAtEpochMillis, action.vehicleIds)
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

    fun onMarkProblem() {
        val ongoing = ongoingJourneyRepository.state.value.journeyOrNull
        diagnostics.log(DiagnosticEvent.ProblemMarked(ongoing?.id, ongoing?.phase?.name))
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
        .map(TerritoryProgress::toExploreTerritoryOverlay)
        .ifEmpty { territories.map(Territory::toUnclaimedTerritoryOverlay) },
    discoveredLocationIds = toDiscoveredLocationIds(),
)

private fun ExploreUiInputs.toUiState(previousStops: ExploreStops) = ExploreUiState(
    nearbyTransitState = area.nearbyTransitState,
    selectedModeFilter = area.modeFilter,
    userPosition = location.userPosition,
    locationState = location.state,
    recenterRequest = controls.recenterRequest,
    territories = progressionState.territoryOverlays,
    activeJourneyTrail = ongoingJourney.toActiveJourneyTrail(),
    currentTerritory = location.toCurrentTerritory(progressionState.progression),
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
    canMarkProblem = canMarkProblem,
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
