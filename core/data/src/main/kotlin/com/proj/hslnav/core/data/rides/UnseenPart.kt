package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo
import kotlin.math.abs

/**
 * Where a **Ride** began or ended when it could not be seen there.
 *
 * @property fix the first one at that **Stop**.
 * @property isContradicted true when the player passed a **Stop** at a time the vehicle was not there.
 * @property visits when the player was at each **Stop** found on the way.
 */
internal class UnseenPart(
    val stop: Int,
    val fix: PlayerFix,
    val isContradicted: Boolean,
    val visits: Map<Int, Long>,
)

/**
 * Follows the player along the trip's **Stops** in the parts where the player and the vehicle were
 * not seen together. [fixes] start with the last one next to the vehicle and lead away from it, so
 * they run back in time when [isBackward] is true.
 */
internal fun VehicleTrack.followStops(fromStop: Int, fixes: List<PlayerFix>, isBackward: Boolean): UnseenPart {
    var stop = fromStop
    var arrival = fixes.first()
    var departure = arrival
    val visits = mutableMapOf<Int, Long>()
    fun result(isContradicted: Boolean) = UnseenPart(stop, arrival, isContradicted, visits)

    val steps = fixes.zipWithNext().takeWhile { (previous, fix) ->
        // Away from the vehicle, the player is no longer on its way.
        isBackward || isSignalGap(previous, fix) || contactAt(fix) != Contact.APART
    }
    for ((previous, fix) in steps) {
        val isGap = isSignalGap(previous, fix)
        val reached = nextStopNear(fix, stop, isBackward, isGap)
        if (reached == null) {
            if (isAtStop(fix, stop)) departure = fix
        } else {
            val isSeenThere = isGap && wasThereDuringGap(reached, fix.atEpochMillis, isEntry = isBackward)
            // Someone walking along the line passes its stops too.
            val isWalking = !isSeenThere && speedBetween(departure, fix) < RideLimits.MIN_VEHICLE_SPEED
            val isPossible = isSeenThere || couldBeAt(reached, fix.atEpochMillis)
            if (isWalking || !isPossible) return result(isContradicted = !isWalking)
            stop = reached
            arrival = fix
            departure = fix
            visits[stop] = fix.atEpochMillis
        }
        // Vehicles leave sooner, so the player waits here for another one.
        if (abs(departure.atEpochMillis - arrival.atEpochMillis) > RideLimits.MAX_DWELL_MILLIS) break
    }
    return result(isContradicted = false)
}

internal fun VehicleTrack.isAtStop(fix: PlayerFix, stop: Int): Boolean =
    stop in stops.indices && fix.isNear(stops[stop].location.position, RideLimits.stopRadiusMeters(vehicle.mode))

/** The phone had no usable location for a while, such as underground or indoors. */
internal fun isSignalGap(one: PlayerFix, other: PlayerFix): Boolean =
    abs(one.atEpochMillis - other.atEpochMillis) >= RideLimits.MIN_GAP_MILLIS

private fun VehicleTrack.nextStopNear(fix: PlayerFix, stop: Int, isBackward: Boolean, isGap: Boolean): Int? {
    val radius = if (isGap) stationRadius() else RideLimits.stopRadiusMeters(vehicle.mode)
    // Without a gap the phone sees most stops. During one it sees none.
    val reach = if (isGap) stops.size else RideLimits.MAX_UNSEEN_STOPS
    val inReach = if (isBackward) stop downTo stop - reach else stop..stop + reach
    return inReach
        .filter { it in stops.indices && fix.isNear(stops[it].location.position, radius) }
        .minByOrNull { stops[it].location.position.distanceMetersTo(fix.position) }
        ?.takeIf { it != stop }
}

/** Entrances to **Metro** stations can be far from the platform. */
internal fun VehicleTrack.stationRadius(): Int =
    if (vehicle.mode == TransitMode.METRO) RideLimits.METRO_STATION_RADIUS_METERS else RideLimits.EXIT_RADIUS_METERS

/** The player waits for the vehicle after going in, and needs time to walk out after it arrives. */
internal fun VehicleTrack.wasThereDuringGap(stop: Int, fixMillis: Long, isEntry: Boolean): Boolean = if (isEntry) {
    wasAtStop(
        stop = stop,
        startMillis = fixMillis - RideLimits.EARLY_TOLERANCE_MILLIS,
        endMillis = fixMillis + RideLimits.MAX_WAIT_MILLIS,
    )
} else {
    val arrival = reachedAtMillis(stop)
    arrival != null && fixMillis - arrival in -RideLimits.EARLY_TOLERANCE_MILLIS..walkOutMillis()
}

/** Getting out of a tunnel takes longer than leaving a tram stop. */
private fun VehicleTrack.walkOutMillis(): Long = when (vehicle.mode) {
    TransitMode.METRO, TransitMode.COMMUTER_RAIL -> RideLimits.MAX_WALK_OUT_MILLIS
    else -> RideLimits.MAX_STREET_WALK_OUT_MILLIS
}

/** The fixes just before [run] that say nothing about the vehicle, from the latest to the earliest. */
internal fun VehicleTrack.unseenBefore(run: SharedRun, fixes: List<PlayerFix>): List<PlayerFix> {
    val before = fixes.filter { it.atEpochMillis < run.first.atEpochMillis }.asReversed()
    val lastBefore = before.firstOrNull() ?: return emptyList()
    return if (isSignalGap(lastBefore, run.first)) {
        listOf(lastBefore)
    } else {
        before.takeWhile { contactAt(it) == Contact.UNKNOWN }
    }
}

/** False when a sighting proves the vehicle was not at the **Stop** around that time. */
internal fun VehicleTrack.couldBeAt(stop: Int, atMillis: Long): Boolean = points.none {
    val isLateArrival = it.atMillis > atMillis + RideLimits.EARLY_TOLERANCE_MILLIS && !it.reached(stop)
    val isEarlyDeparture = it.atMillis < atMillis - RideLimits.LATE_TOLERANCE_MILLIS && it.reached(stop + 1)
    it.reachedStop != null && (isLateArrival || isEarlyDeparture)
}

private fun VehicleTrack.wasAtStop(stop: Int, startMillis: Long, endMillis: Long): Boolean =
    points.any { it.isAtStop && it.reachedStop == stop && it.atMillis in startMillis..endMillis }
