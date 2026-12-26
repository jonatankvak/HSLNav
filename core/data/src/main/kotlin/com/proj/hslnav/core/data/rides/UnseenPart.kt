package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo
import kotlin.math.abs

/**
 * Where a **Ride** began or ended when the vehicle could not be seen there.
 *
 * @property fix the first one at that **Stop**.
 * @property isContradicted true when the player passed a **Stop** at a time the vehicle was not there.
 */
internal class UnseenPart(val stop: Int, val fix: PlayerFix, val isContradicted: Boolean)

/**
 * Follows the player along the trip's **Stops** in the parts where the vehicle was not seen, using
 * the locations saved on the phone. [fixes] start with the last one next to the vehicle and lead
 * away from it, so they run back in time when [isBackward] is true.
 */
internal fun VehicleTrack.followStops(fromStop: Int, fixes: List<PlayerFix>, isBackward: Boolean): UnseenPart {
    var stop = fromStop
    var arrival = fixes.first()
    var departure = arrival
    for ((previous, fix) in fixes.zipWithNext()) {
        val isUnderground = isUndergroundGap(previous, fix)
        val reached = nextStopNear(fix, stop, isBackward, isUnderground)
        if (reached == null) {
            if (isAtStop(fix, stop)) departure = fix
            continue
        }
        // Someone walking along the line passes its stops too.
        val isWalking = !isUnderground && speedBetween(departure, fix) < RideLimits.MIN_VEHICLE_SPEED
        val fits = if (isUnderground) {
            metroFits(reached, fix.atEpochMillis, isEntry = isBackward)
        } else {
            couldBeAt(reached, fix.atEpochMillis)
        }
        if (isWalking || !fits) return UnseenPart(stop, arrival, isContradicted = !isWalking)
        stop = reached
        arrival = fix
        departure = fix
    }
    return UnseenPart(stop, arrival, isContradicted = false)
}

private fun VehicleTrack.isAtStop(fix: PlayerFix, stop: Int): Boolean =
    stop in stops.indices && fix.isNear(stops[stop].location.position, RideLimits.STOP_RADIUS_METERS)

private fun VehicleTrack.isUndergroundGap(one: PlayerFix, other: PlayerFix): Boolean =
    vehicle.mode == TransitMode.METRO &&
        abs(one.atEpochMillis - other.atEpochMillis) >= RideLimits.METRO_MIN_GAP_MILLIS

private fun VehicleTrack.nextStopNear(
    fix: PlayerFix,
    stop: Int,
    isBackward: Boolean,
    isUnderground: Boolean,
): Int? {
    val radius = if (isUnderground) RideLimits.METRO_STATION_RADIUS_METERS else RideLimits.STOP_RADIUS_METERS
    // Above ground the phone sees most stops. Underground it sees none.
    val reach = if (isUnderground) stops.size else RideLimits.MAX_UNSEEN_STOPS
    val inReach = if (isBackward) stop downTo stop - reach else stop..stop + reach
    return inReach
        .filter { it in stops.indices && fix.isNear(stops[it].location.position, radius) }
        .minByOrNull { stops[it].location.position.distanceMetersTo(fix.position) }
        ?.takeIf { it != stop }
}

/** The player waits for the train after going in, and needs time to walk out after it arrives. */
private fun VehicleTrack.metroFits(stop: Int, fixMillis: Long, isEntry: Boolean): Boolean = if (isEntry) {
    wasAtStop(
        stop = stop,
        startMillis = fixMillis - RideLimits.EARLY_TOLERANCE_MILLIS,
        endMillis = fixMillis + RideLimits.METRO_MAX_WAIT_MILLIS,
    )
} else {
    val arrival = reachedAtMillis(stop)
    arrival != null &&
        fixMillis - arrival in
        -RideLimits.EARLY_TOLERANCE_MILLIS..RideLimits.METRO_MAX_WALK_OUT_MILLIS
}

/** A pair of fixes at two stations with nothing between them, as when riding underground. */
internal class MetroPassage(val entry: PlayerFix, val exit: PlayerFix, val stops: IntRange)

internal fun VehicleTrack.metroPassages(fixes: List<PlayerFix>): List<MetroPassage> {
    if (vehicle.mode != TransitMode.METRO) return emptyList()
    return fixes.zipWithNext().mapNotNull { (entry, exit) ->
        val isGap = isUndergroundGap(entry, exit)
        val from = if (isGap) stationNear(entry) else null
        val to = if (isGap) stationNear(exit) else null
        val stops = if (from != null && to != null) from..to else IntRange.EMPTY
        MetroPassage(entry, exit, stops).takeIf { stops.first < stops.last && trainFits(it) }
    }
}

private fun VehicleTrack.trainFits(passage: MetroPassage): Boolean =
    metroFits(passage.stops.first, passage.entry.atEpochMillis, isEntry = true) &&
        metroFits(passage.stops.last, passage.exit.atEpochMillis, isEntry = false)

/** True when the player may have gone down to this train and has not come up again. */
internal fun VehicleTrack.mayCarryUnderground(lastFix: PlayerFix): Boolean {
    val station = if (vehicle.mode == TransitMode.METRO) stationNear(lastFix) else null
    return station != null && metroFits(station, lastFix.atEpochMillis, isEntry = true)
}

private fun VehicleTrack.stationNear(fix: PlayerFix): Int? = stops.indices
    .filter { fix.isNear(stops[it].location.position, RideLimits.METRO_STATION_RADIUS_METERS) }
    .minByOrNull { stops[it].location.position.distanceMetersTo(fix.position) }

/** The fixes just before [run], taken while the vehicle was not seen, from the latest to the earliest. */
internal fun VehicleTrack.unseenBefore(run: SharedRun, fixes: List<PlayerFix>): List<PlayerFix> {
    val before = fixes.filter { it.atEpochMillis < run.first.atEpochMillis }.asReversed()
    val lastBefore = before.firstOrNull() ?: return emptyList()
    return if (isUndergroundGap(lastBefore, run.first)) {
        listOf(lastBefore)
    } else {
        before.takeWhile {
            contactAt(it) ==
                Contact.UNKNOWN
        }
    }
}
