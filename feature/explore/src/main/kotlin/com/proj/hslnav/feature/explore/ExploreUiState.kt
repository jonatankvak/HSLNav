package com.proj.hslnav.feature.explore

import androidx.compose.runtime.Immutable
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.JourneyTrail
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.groupNearbyByStation

@Immutable
data class ExploreSuggestedChallengeUiModel(
    val id: String,
    val title: String,
    val description: String,
    val currentCount: Int,
    val targetCount: Int,
    val xpReward: Int,
)

@Immutable
data class ExploreProgressUiModel(
    val playerLevel: Int = 1,
    val totalXp: Int = 0,
    val xpIntoCurrentLevel: Int = 0,
    val xpNeededForNextLevel: Int = 1,
    val discoveredLocationsCount: Int = 0,
    val trackedNetworkDiscoveredCount: Int = 0,
    val trackedNetworkTotalCount: Int = 0,
    val territoryDiscoveredCount: Int = 0,
    val territoryClaimCount: Int = 0,
    val activeChallenge: ExploreSuggestedChallengeUiModel? = null,
    val hasCompletedAllChallenges: Boolean = false,
) {
    val levelProgressFraction: Float
        get() = if (xpNeededForNextLevel <= 0) {
            1f
        } else {
            (xpIntoCurrentLevel.toFloat() / xpNeededForNextLevel).coerceIn(0f, 1f)
        }

    val explorationProgressFraction: Float
        get() = if (trackedNetworkTotalCount <= 0) {
            0f
        } else {
            (trackedNetworkDiscoveredCount.toFloat() / trackedNetworkTotalCount).coerceIn(0f, 1f)
        }
}

@Immutable
data class ExploreUiState(
    val nearbyTransitState: NearbyTransitUiState = NearbyTransitUiState.Loading,
    val selectedModeFilter: TransitMode? = null,
    val availableModeFilters: List<TransitMode> = DefaultModeFilters,
    /** The player's position inside the HSL Service Area, or null in City Preview. */
    val userPosition: GeoPoint? = null,
    val locationState: LocationState = LocationState.Locating,
    val recenterRequest: Int = 0,
    val territories: List<TerritoryOverlay> = emptyList(),
    val journeyTrails: List<JourneyTrail> = emptyList(),
    val activeJourneyTrail: JourneyTrail? = null,
    val currentTerritoryName: String = DefaultTerritoryName,
    val progress: ExploreProgressUiModel = ExploreProgressUiModel(),
    val discoveredLocationIds: Set<String> = emptySet(),
    val selectedStopId: String? = null,
    val filteredItems: List<NearbyTransitItem> = computeFilteredNearbyItems(
        nearbyTransitState = nearbyTransitState,
        selectedModeFilter = selectedModeFilter,
    ),
    val ongoingJourney: OngoingJourney? = null,
    val startJourneyError: Boolean = false,
    val preciseLocationNeededForStart: Boolean = false,
    val isFieldRecordingActive: Boolean = false,
    val fieldRecordingStoppedReason: String? = null,
    val lastProblemMarkEpochMillis: Long? = null,
    val mapItems: List<TransitMapItem> = filteredItems.toGroupedExploreMapItems(
        discoveredLocationIds = discoveredLocationIds,
        ongoingJourney = ongoingJourney,
    ),
) {
    val isOngoingJourneyActive: Boolean = ongoingJourney != null

    val isCityPreview: Boolean = userPosition == null

    val isOfflineFallback: Boolean =
        (nearbyTransitState as? NearbyTransitUiState.Content)?.isOfflineFallback == true

    val selectedItem: NearbyTransitItem? =
        selectedStopId?.let { id -> filteredItems.firstOrNull { it.location.id == id } }

    val isSelectedItemDiscovered: Boolean =
        selectedItem?.let(::isDiscovered) == true

    fun isDiscovered(item: NearbyTransitItem): Boolean {
        val canonicalId = item.parentStation?.id ?: item.location.id
        return canonicalId in discoveredLocationIds || item.location.id in discoveredLocationIds
    }

    companion object {
        const val DefaultTerritoryName = "Central Helsinki"
        const val HslServiceAreaFallbackName = "HSL Service Area"

        val DefaultModeFilters: List<TransitMode> = listOf(
            TransitMode.METRO,
            TransitMode.TRAM,
            TransitMode.BUS,
            TransitMode.COMMUTER_RAIL,
            TransitMode.FERRY,
        )
    }
}

internal fun computeFilteredNearbyItems(
    nearbyTransitState: NearbyTransitUiState,
    selectedModeFilter: TransitMode?,
): List<NearbyTransitItem> {
    val grouped = (nearbyTransitState as? NearbyTransitUiState.Content)
        ?.items
        ?.groupNearbyByStation()
        .orEmpty()
    return filterNearbyItems(grouped, selectedModeFilter)
}

internal fun filterNearbyItems(
    groupedNearbyItems: List<NearbyTransitItem>,
    selectedModeFilter: TransitMode?,
): List<NearbyTransitItem> = selectedModeFilter?.let { filter ->
    groupedNearbyItems.filter { filter in it.location.modes }
} ?: groupedNearbyItems
