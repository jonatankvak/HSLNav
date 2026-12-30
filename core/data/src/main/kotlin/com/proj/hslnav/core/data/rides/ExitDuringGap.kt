package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo

/**
 * Where the player got off while the phone had no location but the vehicle was still reported.
 *
 * @property isInWalkingRange false when the player came back too far from [stop] to have walked.
 */
internal class ExitDuringGap(val stop: Int, val isInWalkingRange: Boolean)

/** True when the player could have got on or off between the two fixes without being seen. */
internal fun VehicleTrack.wasPlayerLostBetween(one: PlayerFix, other: PlayerFix): Boolean {
    val lostMillis = other.atEpochMillis - one.atEpochMillis
    val knowsVehicle = isReportedAround(other.atEpochMillis) || hasReachedEndBy(other.atEpochMillis)
    return lostMillis >= RideLimits.SHORT_GAP_MILLIS && knowsVehicle
}

/** The fixes around the gap, or null when the phone kept its location until the two were apart. */
internal fun VehicleTrack.lostAroundExit(run: SharedRun, fixes: List<PlayerFix>): Pair<PlayerFix, PlayerFix>? {
    val after = fixes.filter { it.atEpochMillis >= run.last.atEpochMillis }
    // Just after the exit, the vehicle is neither next to the player nor clearly away yet.
    val undecided = after.drop(1).takeWhile { contactAt(it) == Contact.UNKNOWN && isReportedAround(it.atEpochMillis) }
    return after.take(undecided.size + 2).zipWithNext().firstOrNull { (last, next) -> wasPlayerLostBetween(last, next) }
}

/**
 * Null when the vehicle had not reached another **Stop** when the player came back at [next].
 *
 * @param isOnFoot false when the player came back on another vehicle. Where they came back then
 * says nothing about where they got off.
 */
internal fun VehicleTrack.exitDuringGap(last: PlayerFix, next: PlayerFix, isOnFoot: Boolean): ExitDuringGap? {
    val reached = reachedStopAt(last.atEpochMillis) ?: -1
    val firstPossible = if (isAtStopAt(last.atEpochMillis) || isAtStop(last, reached)) reached else reached + 1
    val possible = (firstPossible..stops.lastIndex).filter { stop ->
        val arrival = reachedAtMillis(stop)
        arrival != null && arrival <= next.atEpochMillis + RideLimits.EARLY_TOLERANCE_MILLIS
    }
    val inRange = possible.filter {
        isOnFoot &&
            isInWalkingRange(it, next, next.atEpochMillis - (reachedAtMillis(it) ?: 0L))
    }
    // On the street, the player may have walked past the later stops. In a tunnel they cannot.
    val exit = if (vehicle.mode == TransitMode.METRO) {
        inRange.minByOrNull { stops[it].location.position.distanceMetersTo(next.position) }
    } else {
        inRange.firstOrNull()
    }
    return exit?.let { ExitDuringGap(it, isInWalkingRange = true) }
        ?: possible.firstOrNull()?.let { ExitDuringGap(it, isInWalkingRange = false) }
}

/**
 * The **Stop** where the player got on during a gap, or null when it is not known. After a long
 * gap they may have walked to a later one, so only the last one they could reach is certain.
 */
internal fun VehicleTrack.boardingDuringGap(last: PlayerFix, next: PlayerFix): Int? {
    val reached = reachedStopAt(next.atEpochMillis) ?: return null
    // The vehicle may be about to arrive where the player waits.
    val lastPossible = if (isAtStop(next, reached + 1)) reached + 1 else reached
    val waitedAt = (0..lastPossible)
        .filter { last.isNear(stops[it].location.position, stationRadius()) && leavesAfter(it, last) }
        .minByOrNull { stops[it].location.position.distanceMetersTo(last.position) }
    val walkedTo = (0..lastPossible).lastOrNull { stop ->
        val left = lastTimeAt(stop)
        left != null && isInWalkingRange(stop, last, left - last.atEpochMillis)
    }
    return if (vehicle.mode == TransitMode.METRO || (waitedAt != null && isShortWait(waitedAt, last))) {
        waitedAt
    } else {
        walkedTo ?: waitedAt
    }
}

private fun VehicleTrack.isShortWait(stop: Int, last: PlayerFix): Boolean {
    val left = lastTimeAt(stop)
    return left != null &&
        isAtStop(last, stop) &&
        left - last.atEpochMillis <= RideLimits.MAX_STREET_WALK_OUT_MILLIS
}

private fun VehicleTrack.leavesAfter(stop: Int, fix: PlayerFix): Boolean {
    val left = lastTimeAt(stop)
    return left != null && left >= fix.atEpochMillis - RideLimits.EARLY_TOLERANCE_MILLIS
}

/** Vehicles can pass a **Stop** without halting. */
private fun VehicleTrack.lastTimeAt(stop: Int): Long? = leftAtMillis(stop) ?: reachedAtMillis(stop)

private fun VehicleTrack.isInWalkingRange(stop: Int, fix: PlayerFix, walkedMillis: Long): Boolean {
    val margin = RideLimits.stopRadiusMeters(vehicle.mode)
    val walkedMeters = walkedMillis.coerceAtLeast(0L) / 1_000.0 * RideLimits.WALKING_SPEED
    return stops[stop].location.position.distanceMetersTo(fix.position) <=
        walkedMeters + margin + fix.accuracyAllowance()
}

/** Following the line after a gap suggests that the player never left the vehicle, or drives along. */
internal fun VehicleTrack.isNearLaterStop(position: GeoPoint, stop: Int): Boolean =
    stops.drop(stop + 1).any { it.location.position.distanceMetersTo(position) <= RideLimits.SAME_LINE_METERS }
