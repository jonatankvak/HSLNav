package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.PlayerFix
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.distanceMetersTo

/** Less accurate locations would draw a path the player never took. */
private const val MAX_PATH_ACCURACY_METERS = 50f

/** Smaller moves are noise while standing still. */
private const val MIN_PATH_STEP_METERS = 10f

/** Faster than any HSL vehicle, so the phone was wrong about one of the two places. */
private const val MAX_PATH_SPEED = 50.0

/** While a vehicle is not reported for longer than this, the player's own locations are used. */
private const val MAX_VEHICLE_SILENCE_MILLIS = 60_000L

/** The vehicle's reports can be this much behind the phone's locations. */
private const val VEHICLE_DELAY_MILLIS = 15_000L

/**
 * The way the player went. On a **Ride** it follows the vehicle, because phones jump between
 * stations in tunnels. Everywhere else it follows the player's own locations.
 */
internal fun OngoingJourneyLog.toPath(
    rides: List<MatchedRide>,
    untilMillis: Long = Long.MAX_VALUE,
): List<JourneyPathPoint> {
    val onVehicles = rides.flatMap { vehiclePath(it, untilMillis) }
    val onOwn = fixes.filter { fix ->
        fix.atEpochMillis <= untilMillis &&
            fix.accuracyMeters <= MAX_PATH_ACCURACY_METERS &&
            onVehicles.none { fix.atEpochMillis in it.window }
    }
    return (onOwn.withoutNoise() + onVehicles.flatMap(VehiclePath::points))
        .sortedBy(JourneyPathPoint::recordedAtEpochMillis)
}

/** A stretch in which the vehicle was reported without long breaks. */
private class VehiclePath(val points: List<JourneyPathPoint>) {
    private val from = points.first().recordedAtEpochMillis - VEHICLE_DELAY_MILLIS
    private val to = points.last().recordedAtEpochMillis + VEHICLE_DELAY_MILLIS
    val window: LongRange = from..to
}

/** Empty while it is not certain which vehicle it was. */
private fun OngoingJourneyLog.vehiclePath(ride: MatchedRide, untilMillis: Long): List<VehiclePath> {
    val option = ride.options.singleOrNull()
    val id = option?.vehicle?.id ?: return emptyList()
    val end = if (ride.status == RideStatus.ONGOING) Long.MAX_VALUE else option.exitStop.visitedAtEpochMillis
    val window = option.boardingStop.visitedAtEpochMillis..minOf(end, untilMillis)
    val stretches = mutableListOf<MutableList<JourneyPathPoint>>()
    sightingsOf(id).filter { it.positionAtEpochMillis in window }.forEach { sighting ->
        val point = JourneyPathPoint(sighting.position, sighting.positionAtEpochMillis)
        val current = stretches.lastOrNull()
        val silence = current?.let { point.recordedAtEpochMillis - it.last().recordedAtEpochMillis }
        if (silence != null && silence <= MAX_VEHICLE_SILENCE_MILLIS) {
            current += point
        } else {
            stretches += mutableListOf(point)
        }
    }
    return stretches.map(::VehiclePath)
}

private fun List<PlayerFix>.withoutNoise(): List<JourneyPathPoint> {
    val kept = mutableListOf<PlayerFix>()
    forEach { fix ->
        val last = kept.lastOrNull()
        if (last == null || last.leadsTo(fix)) kept += fix
    }
    return kept.map { JourneyPathPoint(it.position, it.atEpochMillis) }
}

private fun PlayerFix.leadsTo(next: PlayerFix): Boolean {
    val meters = position.distanceMetersTo(next.position)
    val seconds = (next.atEpochMillis - atEpochMillis) / 1_000.0
    return meters >= maxOf(MIN_PATH_STEP_METERS, next.accuracyMeters) && meters <= seconds * MAX_PATH_SPEED
}
