package com.proj.hslnav.feature.journey

import com.proj.hslnav.core.maps.JourneyTrail
import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.dominantTransitMode

sealed interface JourneyDetailUiState {
    data object Loading : JourneyDetailUiState

    data object Error : JourneyDetailUiState

    /** @property rides empty for **Simulated Journeys** and those accepted before rides were saved. */
    data class Content(
        val title: String,
        val isSimulated: Boolean,
        val startedAtEpochMillis: Long,
        val finishedAtEpochMillis: Long,
        val xpEarned: Int,
        val rides: List<JourneyDetailRide>,
        val stops: List<JourneyDetailStop>,
        val trail: JourneyTrail,
        val mapStops: List<TransitMapItem>,
    ) : JourneyDetailUiState
}

/** @property routeName null when the player was not sure which vehicle it was. */
data class JourneyDetailRide(
    val mode: TransitMode,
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
    trail = JourneyTrail(id = journey.id, points = journey.path.map(JourneyPathPoint::position)),
    mapStops = journey.visitedStops.distinctBy(JourneyVisitedStop::transitLocationId).map { stop ->
        val location = stop.toTransitLocation()
        TransitMapItem(
            id = location.id,
            name = location.name,
            position = location.position,
            kind = location.kind,
            modes = location.modes,
            discovered = true,
        )
    },
)

private fun Journey.toDetailRide(ride: JourneyRide): JourneyDetailRide? {
    val from = visitedStops.find { it.stopId == ride.boardingStopId }
    val to = visitedStops.findLast { it.stopId == ride.exitStopId }
    if (from == null || to == null) return null
    return JourneyDetailRide(
        mode = ride.vehicle?.mode ?: from.modes.dominantTransitMode(),
        routeName = ride.vehicle?.routeName,
        fromName = from.toTransitLocation().name,
        toName = to.toTransitLocation().name,
        boardedAtEpochMillis = ride.boardedAtEpochMillis,
        exitedAtEpochMillis = ride.exitedAtEpochMillis,
    )
}
