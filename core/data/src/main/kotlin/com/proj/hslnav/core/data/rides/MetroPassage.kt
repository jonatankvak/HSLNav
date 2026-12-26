package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo

/** Going down at one **Metro** station and coming up at another, with no location between them. */
internal class MetroPassage(val entry: PlayerFix, val exit: PlayerFix, val stops: IntRange)

/** Passages on this train, in travel order. */
internal fun VehicleTrack.metroPassages(fixes: List<PlayerFix>): List<MetroPassage> {
    if (vehicle.mode != TransitMode.METRO) return emptyList()
    return fixes.zipWithNext()
        .filter { (entry, exit) -> isSignalGap(entry, exit) }
        .mapNotNull { (entry, exit) -> passageBetween(entry, exit)?.takeUnless { it.looksLikeWalking(this, fixes) } }
        .fold(emptyList()) { passages, next ->
            val last = passages.lastOrNull()
            // Wi-Fi on a platform can give a location in the middle of the ride.
            if (last != null && last.stops.last == next.stops.first) {
                passages.dropLast(1) + MetroPassage(last.entry, next.exit, last.stops.first..next.stops.last)
            } else {
                passages + next
            }
        }
}

private fun VehicleTrack.passageBetween(entry: PlayerFix, exit: PlayerFix): MetroPassage? {
    val from = stationNear(entry)
    val to = stationNear(exit)
    if (from == null || to == null || from >= to) return null
    val fits = isClearlyAt(from, entry, other = to) &&
        isClearlyAt(to, exit, other = from) &&
        wasThereDuringGap(from, entry.atEpochMillis, isEntry = true) &&
        wasThereDuringGap(to, exit.atEpochMillis, isEntry = false)
    return if (fits) MetroPassage(entry, exit, from..to) else null
}

/** Halfway between two close stations, a walk looks the same as a ride. */
private fun VehicleTrack.isClearlyAt(station: Int, fix: PlayerFix, other: Int): Boolean =
    fix.position.distanceMetersTo(stops[station].location.position) * 2 <=
        fix.position.distanceMetersTo(stops[other].location.position)

/**
 * Close stations can be walked between in the time a ride takes. Someone who walked had already
 * passed the first station when the signal was lost, or only reached the second one afterwards.
 */
private fun MetroPassage.looksLikeWalking(track: VehicleTrack, fixes: List<PlayerFix>): Boolean {
    if (speedBetween(entry, exit) >= RideLimits.MIN_VEHICLE_SPEED) return false
    val before = fixes.filter { entry.atEpochMillis - it.atEpochMillis in 1..RideLimits.PASSING_MILLIS }
    val after = fixes.filter { it.atEpochMillis - exit.atEpochMillis in 1..RideLimits.PASSING_MILLIS }
    return track.anyNearer(stops.first, before, than = entry) || track.anyNearer(stops.last, after, than = exit)
}

private fun VehicleTrack.anyNearer(station: Int, fixes: List<PlayerFix>, than: PlayerFix): Boolean {
    val place = stops[station].location.position
    val limit = than.position.distanceMetersTo(place) - RideLimits.PASSING_METERS
    return fixes.any { it.position.distanceMetersTo(place) < limit }
}

/** True when the player may have gone down to this train and has not come up again. */
internal fun VehicleTrack.mayCarryUnderground(lastFix: PlayerFix): Boolean {
    val station = if (vehicle.mode == TransitMode.METRO) stationNear(lastFix) else null
    return station != null && wasThereDuringGap(station, lastFix.atEpochMillis, isEntry = true)
}

private fun VehicleTrack.stationNear(fix: PlayerFix): Int? = stops.indices
    .filter { fix.isNear(stops[it].location.position, RideLimits.METRO_STATION_RADIUS_METERS) }
    .minByOrNull { stops[it].location.position.distanceMetersTo(fix.position) }
