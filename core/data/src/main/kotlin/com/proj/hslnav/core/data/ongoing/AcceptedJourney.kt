package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.PlayerFix
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop

/** Less accurate locations would draw a path the player never took. */
private const val MAX_PATH_ACCURACY_METERS = 100f

internal fun List<PlayerFix>.toPath(untilMillis: Long = Long.MAX_VALUE): List<JourneyPathPoint> =
    filter { it.accuracyMeters <= MAX_PATH_ACCURACY_METERS && it.atEpochMillis <= untilMillis }
        .map { JourneyPathPoint(it.position, it.atEpochMillis) }

/** The **Verified Rides** as a **Journey**, or null when there are none. */
internal fun OngoingJourneyLog.toAcceptedJourney(rides: List<MatchedRide>, nowMillis: Long): Journey? {
    val verified = rides.filter { it.status == RideStatus.VERIFIED }.mapNotNull(MatchedRide::sharedRide)
    if (verified.isEmpty()) return null
    val stops = verified.flatMap(Ride::stops)
    val from = stops.first().stop.location.name
    val to = stops.last().stop.location.name
    // Vehicle clocks can be slightly ahead of the phone's.
    val startedAt = minOf(startedAtEpochMillis, stops.first().visitedAtEpochMillis)
    val finishedAt = maxOf(finishedAtEpochMillis ?: nowMillis, stops.last().visitedAtEpochMillis)
    return Journey(
        id = id,
        title = if (from == to) from else "$from – $to",
        source = JourneySource.LIVE_GPS,
        startedAtEpochMillis = startedAt,
        finishedAtEpochMillis = finishedAt,
        visitedStops = stops.map(RideStop::toVisitedStop).withoutRepeats(),
        path = fixes.toPath(untilMillis = finishedAt),
        rides = verified.map(Ride::toJourneyRide),
    )
}

/** Changing vehicles at a **Stop** visits it once. */
private fun List<JourneyVisitedStop>.withoutRepeats(): List<JourneyVisitedStop> =
    filterIndexed { index, stop -> index == 0 || this[index - 1].stopId != stop.stopId }

private fun RideStop.toVisitedStop() = JourneyVisitedStop(
    stopId = stop.location.id,
    stopName = stop.location.name,
    stopPosition = stop.location.position,
    stopKind = stop.location.kind,
    modes = stop.location.modes,
    visitedAtEpochMillis = visitedAtEpochMillis,
    parentStationId = stop.parentStation?.id,
    parentStationName = stop.parentStation?.name,
    parentStationPosition = stop.parentStation?.position,
)

private fun Ride.toJourneyRide() = JourneyRide(
    vehicle = vehicle?.let {
        JourneyRideVehicle(
            mode = it.mode,
            routeId = it.routeId,
            routeName = it.routeName,
            directionId = it.directionId,
            tripId = it.tripId,
            serviceDate = it.serviceDate,
        )
    },
    boardingStopId = boardingStop.stop.location.id,
    boardedAtEpochMillis = boardingStop.visitedAtEpochMillis,
    exitStopId = exitStop.stop.location.id,
    exitedAtEpochMillis = exitStop.visitedAtEpochMillis,
)
