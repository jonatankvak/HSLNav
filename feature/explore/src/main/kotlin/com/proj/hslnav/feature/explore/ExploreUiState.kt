package com.proj.hslnav.feature.explore

import androidx.compose.runtime.Immutable
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.groupNearbyByStation

/**
 * Simulated progression and challenge data for the first playable Explore screen.
 * Replaced by live [com.proj.hslnav.core.data.progression.ProgressionRepository] state once
 * journey recording is wired end-to-end.
 */
@Immutable
data class SimulatedExplorationProgress(
    val playerLevel: Int = 3,
    val totalXp: Int = 420,
    val xpIntoCurrentLevel: Int = 120,
    val xpForNextLevel: Int = 200,
    val discoveredStopsCount: Int = 14,
    val totalAreaStopsCount: Int = 36,
    val territoryDiscoveredCount: Int = 9,
    val territoryTargetCount: Int = 16,
    val challengeTitle: String = "Discover 3 tram stops in Kallio",
    val challengeCurrentCount: Int = 1,
    val challengeTargetCount: Int = 3,
    val challengeXpReward: Int = 50,
) {
    val levelProgressFraction: Float
        get() = if (xpForNextLevel <= 0) {
            1f
        } else {
            (xpIntoCurrentLevel.toFloat() / xpForNextLevel).coerceIn(0f, 1f)
        }

    val explorationProgressFraction: Float
        get() = if (totalAreaStopsCount <= 0) {
            0f
        } else {
            (discoveredStopsCount.toFloat() / totalAreaStopsCount).coerceIn(0f, 1f)
        }

    val challengeProgressFraction: Float
        get() = if (challengeTargetCount <= 0) {
            1f
        } else {
            (challengeCurrentCount.toFloat() / challengeTargetCount).coerceIn(0f, 1f)
        }
}

@Immutable
data class ExploreUiState(
    val nearbyTransitState: NearbyTransitUiState = NearbyTransitUiState.Loading,
    val selectedModeFilter: TransitMode? = null,
    val availableModeFilters: List<TransitMode> = DefaultModeFilters,
    val userPosition: GeoPoint = HelsinkiCenter,
    val isCityPreview: Boolean = false,
    val recenterRequest: Int = 0,
    val territories: List<TerritoryOverlay> = emptyList(),
    val currentTerritoryName: String = DefaultTerritoryName,
    val progress: SimulatedExplorationProgress = SimulatedExplorationProgress(),
    val selectedStopId: String? = null,
) {
    private val nearbyLocations: List<NearbyTransitItem>
        get() {
            val content = nearbyTransitState as? NearbyTransitUiState.Content ?: return emptyList()
            return content.items.groupNearbyByStation()
        }

    val filteredItems: List<NearbyTransitItem>
        get() {
            val filter = selectedModeFilter ?: return nearbyLocations
            return nearbyLocations.filter { filter in it.location.modes }
        }

    val isFilteredEmpty: Boolean
        get() = nearbyTransitState is NearbyTransitUiState.Content && filteredItems.isEmpty()

    val isOfflineFallback: Boolean
        get() = (nearbyTransitState as? NearbyTransitUiState.Content)?.isOfflineFallback == true

    val mapItems: List<TransitMapItem>
        get() = filteredItems.toExploreMapItems(isDiscovered = ::isSimulatedDiscovered)

    val selectedItem: NearbyTransitItem?
        get() = selectedStopId?.let { id -> filteredItems.firstOrNull { it.location.id == id } }

    val isSelectedItemDiscovered: Boolean
        get() {
            val id = selectedStopId ?: return false
            val index = filteredItems.indexOfFirst { it.location.id == id }
            return index >= 0 && isSimulatedDiscovered(id, index)
        }

    companion object {
        const val DefaultTerritoryName = "Central Helsinki"

        val DefaultModeFilters: List<TransitMode> = listOf(
            TransitMode.METRO,
            TransitMode.TRAM,
            TransitMode.BUS,
            TransitMode.COMMUTER_RAIL,
            TransitMode.FERRY,
        )

        internal fun isSimulatedDiscovered(locationId: String, index: Int): Boolean =
            (locationId.hashCode() and Int.MAX_VALUE) % 3 == 0 || index == 0
    }
}
