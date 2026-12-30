package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop

/** The **Verified Rides** as a **Journey**, or null when there are none. */
internal fun OngoingJourneyRecord.toAcceptedJourney(matches: RideMatches, nowMillis: Long): Journey? {
    val verified = matches.rides.filter { it.status == RideStatus.VERIFIED }.mapNotNull(MatchedRide::sharedRide)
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
        path = toRideLog(nowMillis).toPath(matches, untilMillis = finishedAt),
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
    mode = mode,
)
