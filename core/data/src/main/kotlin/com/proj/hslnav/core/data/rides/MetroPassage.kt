package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo

/** Going down at one **Metro** station and coming up at another, with no location between them. */
internal class MetroPassage(val entry: PlayerFix, val exit: PlayerFix, val stops: IntRange)

/** Passages on this train, in travel order. */
internal fun VehicleTrack.metroPassages(fixes: List<PlayerFix>): List<MetroPassage> {
    if (vehicle.mode != TransitMode.METRO) return emptyList()
    return fixes.zipWithNext()
        .filter { (entry, exit) -> isSignalGap(entry, exit) }
        .mapNotNull { (entry, exit) ->
            passageBetween(entry, exit)?.takeUnless {
                it.isPassingAtSpeed(fixes) ||
                    it.looksLikeWalking(this, fixes)
            }
        }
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
    if (speedBetween(entry, exit) >= RideLimits.MIN_RIDE_SPEED) return false
    val before = fixes.filter { entry.atEpochMillis - it.atEpochMillis in 1..RideLimits.PASSING_MILLIS }
    val after = fixes.filter { it.atEpochMillis - exit.atEpochMillis in 1..RideLimits.PASSING_MILLIS }
    val from = track.stops[stops.first].location.position
    val to = track.stops[stops.last].location.position
    val metersPastFrom = entry.position.metersAlong(from, to)
    val metersBeforeTo = from.distanceMetersTo(to) - exit.position.metersAlong(from, to)
    val hadPassedFrom = metersPastFrom >= RideLimits.PASSING_METERS &&
        before.any { it.position.metersAlong(from, to) <= metersPastFrom - RideLimits.PASSING_METERS }
    val reachesToLater = metersBeforeTo >= RideLimits.PASSING_METERS &&
        after.any {
            it.position.metersAlong(from, to) - exit.position.metersAlong(from, to) >= RideLimits.PASSING_METERS
        }
    return hadPassedFrom || reachesToLater
}

/** Nobody rides or drives into a station, so the player went past it. */
private fun MetroPassage.isPassingAtSpeed(fixes: List<PlayerFix>): Boolean {
    val before = fixes.lastOrNull { entry.atEpochMillis - it.atEpochMillis >= RideLimits.STANDING_MILLIS }
    val after = fixes.firstOrNull { it.atEpochMillis - exit.atEpochMillis >= RideLimits.STANDING_MILLIS }
    return listOf(before to entry, exit to after).any { (from, to) ->
        from != null && to != null && !isSignalGap(from, to) && speedBetween(from, to) >= RideLimits.MIN_RIDE_SPEED
    }
}

/** How far this is along the straight line between two stations, whichever street it is on. */
private fun GeoPoint.metersAlong(from: GeoPoint, to: GeoPoint): Double {
    val length = from.distanceMetersTo(to).toDouble()
    val fromStart = distanceMetersTo(from).toDouble()
    val fromEnd = distanceMetersTo(to).toDouble()
    return (fromStart * fromStart - fromEnd * fromEnd + length * length) / (2 * length)
}

/** True when the player may have gone down to this train and has not come up again. */
internal fun VehicleTrack.mayCarryUnderground(lastFix: PlayerFix): Boolean {
    val station = if (vehicle.mode == TransitMode.METRO) stationNear(lastFix) else null
    return station != null && wasThereDuringGap(station, lastFix.atEpochMillis, isEntry = true)
}

private fun VehicleTrack.stationNear(fix: PlayerFix): Int? = stops.indices
    .filter { fix.isNear(stops[it].location.position, RideLimits.METRO_STATION_RADIUS_METERS) }
    .minByOrNull { stops[it].location.position.distanceMetersTo(fix.position) }
