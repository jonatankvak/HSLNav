package com.proj.hslnav.feature.journey

import com.proj.hslnav.core.maps.JourneyMapData
import com.proj.hslnav.core.maps.toMapData
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.TransitMode

sealed interface JourneyDetailUiState {
    data object Loading : JourneyDetailUiState

    data object Error : JourneyDetailUiState

    /** @property rides empty for simulated **Journeys** and those accepted before rides were saved. */
    data class Content(
        val title: String,
        val isSimulated: Boolean,
        val startedAtEpochMillis: Long,
        val finishedAtEpochMillis: Long,
        val xpEarned: Int,
        val rides: List<JourneyDetailRide>,
        val stops: List<JourneyDetailStop>,
        val map: JourneyMapData,
    ) : JourneyDetailUiState
}

/**
 * @property mode null when the vehicles it could have been have different modes.
 * @property routeName null when the player was not sure which vehicle it was.
 */
data class JourneyDetailRide(
    val mode: TransitMode?,
    val routeName: String?,
    val fromName: String,
    val toName: String,
    val boardedAtEpochMillis: Long,
    val exitedAtEpochMillis: Long,
)

data class JourneyDetailStop(
    val name: String,
    val visitedAtEpochMillis: Long,
)

internal fun JourneyHistoryEntry.toDetail() = JourneyDetailUiState.Content(
    title = journey.title,
    isSimulated = journey.source == JourneySource.SIMULATED,
    startedAtEpochMillis = journey.startedAtEpochMillis,
    finishedAtEpochMillis = journey.finishedAtEpochMillis,
    xpEarned = xpEarned,
    rides = journey.rides.mapNotNull(journey::toDetailRide),
    stops = journey.visitedStops.map { JourneyDetailStop(it.toTransitLocation().name, it.visitedAtEpochMillis) },
    map = journey.toMapData(),
)

private fun Journey.toDetailRide(ride: JourneyRide): JourneyDetailRide? {
    val from = visitedStops.find { it.stopId == ride.boardingStopId }
    val to = visitedStops.findLast { it.stopId == ride.exitStopId }
    if (from == null || to == null) return null
    return JourneyDetailRide(
        mode = ride.mode,
        routeName = ride.vehicle?.routeName,
        fromName = from.toTransitLocation().name,
        toName = to.toTransitLocation().name,
        boardedAtEpochMillis = ride.boardedAtEpochMillis,
        exitedAtEpochMillis = ride.exitedAtEpochMillis,
    )
}
