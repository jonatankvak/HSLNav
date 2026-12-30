package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo
import com.proj.hslnav.core.model.groupNearbyByStation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where Explore is. [territory] is the one around the player, or around central Helsinki in **City Preview**. */
internal data class ExploreLocation(
    val state: LocationState = LocationState.Locating,
    /** The player's position inside the **HSL Service Area**, or null in **City Preview**. */
    val userPosition: GeoPoint? = null,
    val territory: Territory? = null,
)

/** The stops loaded around Explore, after **Station Grouping**, and what the player picked from them. */
internal data class ExploreArea(
    val nearbyTransitState: NearbyTransitUiState = NearbyTransitUiState.Loading,
    val groupedItems: List<NearbyTransitItem> = emptyList(),
    val loadedAround: GeoPoint = HelsinkiCenter,
    val modeFilter: TransitMode? = null,
    val selectedStopId: String? = null,
) {
    val visibleItems: List<NearbyTransitItem> =
        if (modeFilter == null) groupedItems else groupedItems.filter { modeFilter in it.location.modes }

    fun loading(): ExploreArea = copy(
        nearbyTransitState = NearbyTransitUiState.Loading,
        groupedItems = emptyList(),
        selectedStopId = null,
    )

    fun withoutHiddenSelection(): ExploreArea =
        if (selectedStopId == null || visibleItems.any { it.location.id == selectedStopId }) {
            this
        } else {
            copy(selectedStopId = null)
        }
}

/**
 * Follows the player and keeps the stops around them loaded, or those around central Helsinki in **City Preview**.
 * Call it from the main thread. Loads run in [scope].
 */
internal class ExploreAreaFeed(
    private val scope: CoroutineScope,
    private val nearbyTransitRepository: NearbyTransitRepository,
    private val territoryRepository: TerritoryRepository,
    private val dispatchers: ExploreDispatchers,
) {
    private val mutableArea = MutableStateFlow(ExploreArea())
    val area: StateFlow<ExploreArea> = mutableArea.asStateFlow()

    private var search = Search(center = HelsinkiCenter, isAroundPlayer = false)
    private var loadJob: Job? = null

    /** Resolves [state] once for everything Explore shows, and reloads the stops when it is far enough away. */
    suspend fun moveTo(state: LocationState): ExploreLocation {
        val player = (state as? LocationState.Fix)?.let { territoryRepository.locateInServiceArea(it.position) }
        followTo(
            next = Search(center = player?.position ?: HelsinkiCenter, isAroundPlayer = player != null),
            hasFix = state is LocationState.Fix,
        )
        return ExploreLocation(
            state = state,
            userPosition = player?.position,
            territory = (player ?: territoryRepository.locateInServiceArea(HelsinkiCenter))?.territory,
        )
    }

    fun load(forceRefresh: Boolean) {
        loadJob?.cancel()
        val center = search.center
        loadJob = scope.launch {
            val result = withContext(dispatchers.io) {
                nearbyTransitRepository.getNearbyTransit(
                    latitude = center.latitude,
                    longitude = center.longitude,
                    radiusMeters = SearchRadiusMeters,
                    forceRefresh = forceRefresh,
                )
            }
            val groupedItems = withContext(dispatchers.computation) {
                result.getOrNull()?.items?.groupNearbyByStation().orEmpty()
            }
            mutableArea.update { current ->
                val hasStops = current.nearbyTransitState is NearbyTransitUiState.Content
                if (result.isFailure && hasStops) {
                    current
                } else {
                    current.copy(
                        nearbyTransitState = result.toNearbyTransitUiState(),
                        groupedItems = groupedItems,
                        loadedAround = if (result.isSuccess) center else current.loadedAround,
                    ).withoutHiddenSelection()
                }
            }
        }
    }

    /** Loads again without the cache. Stops already shown stay visible until the new ones arrive. */
    fun retry() {
        mutableArea.update { if (it.nearbyTransitState is NearbyTransitUiState.Content) it else it.loading() }
        load(forceRefresh = true)
    }

    /** Shows only [mode]. Null, or the mode already selected, shows every mode again. */
    fun selectMode(mode: TransitMode?) {
        mutableArea.update { it.copy(modeFilter = if (mode == it.modeFilter) null else mode).withoutHiddenSelection() }
    }

    fun selectStop(stopId: String?) {
        mutableArea.update { it.copy(selectedStopId = stopId) }
    }

    private fun followTo(next: Search, hasFix: Boolean) {
        val movedMeters = next.center.distanceMetersTo(search.center)
        val isFirstUserFix = next.isAroundPlayer && !search.isAroundPlayer
        if (movedMeters < ReloadDistanceMeters) {
            if (search.isAroundPlayer != next.isAroundPlayer) {
                search = search.copy(isAroundPlayer = next.isAroundPlayer)
            }
            return
        }

        // Let a running load finish during a fast ride, except when replacing the initial
        // HelsinkiCenter fallback with the player's first resolved GPS fix.
        val isShortMove = !isFirstUserFix && hasFix && movedMeters < SearchRadiusMeters
        if (isShortMove && loadJob?.isActive == true) return

        search = next
        // Stops loaded close by are still nearby, so they stay visible while reloading.
        if (next.center.distanceMetersTo(area.value.loadedAround) >= SearchRadiusMeters) {
            mutableArea.update { it.loading() }
        }
        load(forceRefresh = false)
    }

    /** Where stops were last asked for, which stays behind the player until they have moved far enough. */
    private data class Search(val center: GeoPoint, val isAroundPlayer: Boolean)

    private companion object {
        const val SearchRadiusMeters = 800
        const val ReloadDistanceMeters = 100
    }
}
