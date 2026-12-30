package com.proj.hslnav.feature.explore

import androidx.compose.runtime.Immutable
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.JourneyTrail
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TransitMode

/** The **Territory** around Explore. The counts are zero between **Territories**. */
@Immutable
data class ExploreCurrentTerritory(
    val name: String = ExploreUiState.DefaultTerritoryName,
    val discoveredCount: Int = 0,
    val claimCount: Int = 0,
)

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
    val activeJourneyTrail: JourneyTrail? = null,
    val currentTerritory: ExploreCurrentTerritory = ExploreCurrentTerritory(),
    val progression: PlayerProgression = NewPlayerProgression,
    val stops: ExploreStops = ExploreStops(),
    val selectedStopId: String? = null,
    val ongoingJourney: OngoingJourney? = null,
    val startJourneyError: Boolean = false,
    val preciseLocationNeededForStart: Boolean = false,
    val canMarkProblem: Boolean = false,
) {
    val isOngoingJourneyActive: Boolean = ongoingJourney != null

    val isCityPreview: Boolean = userPosition == null

    val isOfflineFallback: Boolean =
        (nearbyTransitState as? NearbyTransitUiState.Content)?.isOfflineFallback == true

    val selectedStop: ExploreStop? =
        selectedStopId?.let { id -> stops.nearby.firstOrNull { it.item.location.id == id } }

    val hasCompletedAllChallenges: Boolean =
        progression.activeSuggestedChallenge == null && progression.completedChallenges.isNotEmpty()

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

internal val NewPlayerProgression: PlayerProgression = ProgressionEngine.derive(
    journeys = emptyList(),
    territories = emptyList(),
    modeStopCatalogs = emptyList(),
)
