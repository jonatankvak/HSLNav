package com.helstop.feature.explore

import androidx.compose.runtime.Immutable
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.location.LocationState
import com.helstop.core.maps.JourneyTrail
import com.helstop.core.maps.TerritoryOverlay
import com.helstop.core.model.Achievement
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.SuggestedChallenge
import com.helstop.core.model.TransitMode

/**
 * The **Territory** around Explore. The counts are zero between **Territories**.
 *
 * @property discoveredCount never more than [claimCount], where the progress ends.
 */
@Immutable
data class ExploreCurrentTerritory(
    val name: String = ExploreUiState.DefaultTerritoryName,
    val discoveredCount: Int = 0,
    val milestoneCount: Int = 0,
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
    /** Non-null when an accepted **Ongoing Journey** is showing its rewards on Explore (`DESIGN.md` §7.3). */
    val rewards: ExploreRewardsUiState? = null,
    /** Why the last tap on **Start** did not start a journey, until the player closes it. */
    val startNotice: ExploreNotice? = null,
) {
    val isShowingRewards: Boolean = rewards != null

    val isOngoingJourneyActive: Boolean = ongoingJourney != null

    val isCityPreview: Boolean = userPosition == null

    val isFindingPlayer: Boolean = isCityPreview && locationState == LocationState.Locating

    val selectedStop: ExploreStop? =
        selectedStopId?.let { id -> stops.nearby.firstOrNull { it.item.location.id == id } }

    /** Decides what the big button does, also while a selected stop covers the notice itself. */
    val notice: ExploreNotice? = noticeFor(locationState, isCityPreview, startNotice)

    /** Null when there is nothing to suggest. The row then goes away. */
    val nowRow: ExploreNowRow? = selectedStop?.let(ExploreNowRow::SelectedStop)
        ?: notice?.let(ExploreNowRow::Notice)
        ?: progression.activeSuggestedChallenge?.toGoal()
        ?: progression.nextAchievement?.toGoal()

    val stopsLine: ExploreStopsLine = nearbyTransitState.toStopsLine(
        stops = stops.nearby,
        modeFilter = selectedModeFilter,
        isCityPreview = isCityPreview,
    )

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

private fun SuggestedChallenge.toGoal() = ExploreNowRow.Goal(
    eyebrow = "Suggested challenge",
    title = title,
    currentCount = currentCount,
    targetCount = targetCount,
    xpReward = xpReward,
)

private fun Achievement.toGoal() = ExploreNowRow.Goal(
    eyebrow = "Next achievement",
    title = title,
    currentCount = currentCount,
    targetCount = targetCount,
    xpReward = xpReward,
)

internal val NewPlayerProgression: PlayerProgression = ProgressionEngine.derive(
    journeys = emptyList(),
    territories = emptyList(),
    modeStopCatalogs = emptyList(),
)
