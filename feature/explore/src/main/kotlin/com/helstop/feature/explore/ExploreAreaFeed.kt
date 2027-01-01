package com.helstop.feature.explore

import com.helstop.core.data.nearby.NearbyTransitRepository
import com.helstop.core.data.territory.TerritoryRepository
import com.helstop.core.location.LocationRepository
import com.helstop.core.location.LocationState
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.HelsinkiCenter
import com.helstop.core.model.NearbyTransitData
import com.helstop.core.model.NearbyTransitItem
import com.helstop.core.model.Territory
import com.helstop.core.model.TransitMode
import com.helstop.core.model.distanceMetersTo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SearchRadiusMeters = 800
private const val ReloadDistanceMeters = 100

/** Where Explore is. [territory] is the one around the player, or around central Helsinki in **City Preview**. */
internal data class ExploreLocation(
    val state: LocationState = LocationState.Locating,
    /** The player's position inside the **HSL Service Area**, or null in **City Preview**. */
    val userPosition: GeoPoint? = null,
    val territory: Territory? = null,
)

/**
 * Where Explore is, the **Transit Locations** loaded around it, and what the player picked from them.
 * Every change returns a new snapshot, so [ExploreAreaFeed] can apply it atomically.
 */
internal data class ExploreArea(
    val location: ExploreLocation = ExploreLocation(),
    val nearbyTransitState: NearbyTransitUiState = NearbyTransitUiState.Loading,
    val modeFilter: TransitMode? = null,
    val selectedStopId: String? = null,
    val search: StopSearch = StopSearch(),
    private val loadedItems: List<NearbyTransitItem> = emptyList(),
    private val loadedAround: GeoPoint = HelsinkiCenter,
) {
    val visibleItems: List<NearbyTransitItem> =
        if (modeFilter == null) loadedItems else loadedItems.filter { modeFilter in it.location.modes }

    /** Follows the player, and searches again when they are far enough from the last search. */
    fun movedTo(location: ExploreLocation): ExploreArea {
        val moved = copy(location = location)
        val center = location.userPosition ?: HelsinkiCenter
        val isAroundPlayer = location.userPosition != null
        val movedMeters = center.distanceMetersTo(search.center)
        // Let a running search finish during a fast ride, except when replacing the initial
        // HelsinkiCenter fallback with the player's first resolved GPS fix.
        val isFirstUserFix = isAroundPlayer && !search.isAroundPlayer
        val isShortMove = !isFirstUserFix &&
            location.state is LocationState.Fix &&
            movedMeters < SearchRadiusMeters

        return when {
            movedMeters < ReloadDistanceMeters -> moved.copy(search = search.copy(isAroundPlayer = isAroundPlayer))
            isShortMove && search.isRunning -> moved
            else -> {
                val searching = moved.copy(search = search.next(center, isAroundPlayer, forceRefresh = false))
                // Stops loaded close by are still nearby, so they stay visible while reloading.
                if (center.distanceMetersTo(loadedAround) >= SearchRadiusMeters) searching.loading() else searching
            }
        }
    }

    fun retried(): ExploreArea {
        val searching = copy(search = search.next(search.center, search.isAroundPlayer, forceRefresh = true))
        return if (nearbyTransitState is NearbyTransitUiState.Content) searching else searching.loading()
    }

    /** Applies the [result] of [finished], unless another search has replaced it. */
    fun loaded(finished: StopSearch, result: Result<NearbyTransitData>): ExploreArea {
        if (finished.number != search.number) return this
        val idle = copy(search = search.copy(isRunning = false))
        val shown = nearbyTransitState as? NearbyTransitUiState.Content
        val loaded = result.toNearbyTransitUiState()
        val showsSavedStops = loaded == NearbyTransitUiState.Content(StopsFreshness.OFFLINE) ||
            (result.isFailure && shown != null)
        val isRepeated = finished.forceRefresh && shown != null && shown.freshness != StopsFreshness.CURRENT
        val newState = when {
            !showsSavedStops -> loaded
            isRepeated -> NearbyTransitUiState.Content(StopsFreshness.STILL_OFFLINE)
            else -> NearbyTransitUiState.Content(StopsFreshness.OFFLINE)
        }
        return when {
            result.isSuccess -> idle.copy(
                nearbyTransitState = newState,
                loadedItems = result.getOrNull()?.items.orEmpty(),
                loadedAround = finished.center,
            ).withoutHiddenSelection()

            // The stops already shown are better than none.
            shown != null -> idle.copy(nearbyTransitState = newState)

            else -> idle.copy(nearbyTransitState = newState, loadedItems = emptyList()).withoutHiddenSelection()
        }
    }

    fun withModeToggled(mode: TransitMode?): ExploreArea =
        copy(modeFilter = if (mode == modeFilter) null else mode).withoutHiddenSelection()

    private fun loading(): ExploreArea = copy(
        nearbyTransitState = NearbyTransitUiState.Loading,
        loadedItems = emptyList(),
        selectedStopId = null,
    )

    private fun withoutHiddenSelection(): ExploreArea =
        if (selectedStopId == null || visibleItems.any { it.location.id == selectedStopId }) {
            this
        } else {
            copy(selectedStopId = null)
        }
}

/** The last search for stops. Its [center] stays behind the player until they have moved far enough. */
internal data class StopSearch(
    val center: GeoPoint = HelsinkiCenter,
    val isAroundPlayer: Boolean = false,
    val forceRefresh: Boolean = false,
    /** Tells searches apart, also when the player retries at the same place. */
    val number: Int = 0,
    val isRunning: Boolean = true,
) {
    fun next(center: GeoPoint, isAroundPlayer: Boolean, forceRefresh: Boolean) =
        StopSearch(center, isAroundPlayer, forceRefresh, number = number + 1)
}

/**
 * Follows the player and keeps the stops around them loaded, or those around central Helsinki in **City Preview**.
 * The first search starts right away. Everything runs in [scope], and every function can be called from any thread.
 */
internal class ExploreAreaFeed(
    scope: CoroutineScope,
    private val locationRepository: LocationRepository,
    private val nearbyTransitRepository: NearbyTransitRepository,
    private val territoryRepository: TerritoryRepository,
) {
    private val mutableArea = MutableStateFlow(ExploreArea())

    /**
     * Location is observed only while this is collected. The value stays current without a collector: it keeps the last
     * location, and still gets loaded stops and the player's choices.
     */
    val area: StateFlow<ExploreArea> = mutableArea.asStateFlow()

    /** Says that [ExploreArea.search] may be new. Collecting [mutableArea] for that would keep location updates on. */
    private val searchChanges = Channel<Unit>(Channel.CONFLATED).apply { trySend(Unit) }

    init {
        scope.launch {
            mutableArea.subscriptionCount
                .map { it > 0 }
                .distinctUntilChanged()
                .collectLatest { isCollected -> if (isCollected) followPlayer() }
        }
        scope.launch {
            searchChanges.receiveAsFlow()
                .map { mutableArea.value.search }
                .distinctUntilChangedBy(StopSearch::number)
                .collectLatest(::load)
        }
    }

    /** Loads again without the cache. Stops already shown stay visible until the new ones arrive. */
    fun retry() {
        mutableArea.update(ExploreArea::retried)
        searchChanges.trySend(Unit)
    }

    /** Shows only [mode]. Null, or the mode already selected, shows every mode again. */
    fun selectMode(mode: TransitMode?) {
        mutableArea.update { it.withModeToggled(mode) }
    }

    fun selectStop(stopId: String?) {
        mutableArea.update { it.copy(selectedStopId = stopId) }
    }

    private suspend fun followPlayer() {
        val lastState = mutableArea.value.location.state
        locationRepository.observeLocation()
            // Observing again starts with Locating, so keep the last fix until something new arrives.
            .dropWhile { it == LocationState.Locating && lastState is LocationState.Fix }
            .onEach { state ->
                val location = locate(state)
                mutableArea.update { it.movedTo(location) }
                searchChanges.trySend(Unit)
            }
            .catch { error -> logStreamFailure("location", error) }
            .collect()
    }

    /** Resolves [state] once for everything Explore shows. */
    private suspend fun locate(state: LocationState): ExploreLocation {
        val player = (state as? LocationState.Fix)?.let { territoryRepository.locateInServiceArea(it.position) }
        return ExploreLocation(
            state = state,
            userPosition = player?.position,
            territory = (player ?: territoryRepository.locateInServiceArea(HelsinkiCenter))?.territory,
        )
    }

    private suspend fun load(search: StopSearch) {
        val result = nearbyTransitRepository.getNearbyTransit(
            latitude = search.center.latitude,
            longitude = search.center.longitude,
            radiusMeters = SearchRadiusMeters,
            forceRefresh = search.forceRefresh,
        )
        mutableArea.update { it.loaded(search, result) }
    }
}
