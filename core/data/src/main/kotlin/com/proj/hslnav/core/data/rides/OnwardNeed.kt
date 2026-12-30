package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.distanceMetersTo

/**
 * The player left [place] quickly, so another vehicle must have taken them on there.
 *
 * @property isTooEarlyToTell true while that vehicle may not have been noticed yet.
 */
internal data class OnwardNeed(val place: GeoPoint, val window: LongRange, val isTooEarlyToTell: Boolean)

/** @param runs the ones next to this vehicle. */
internal fun VehicleTrack.tookPlayerOn(need: OnwardNeed, runs: List<SharedRun>, fixes: List<PlayerFix>): Boolean {
    val isUnderground = metroPassages(fixes).any { passage ->
        passage.entry.atEpochMillis in need.window && isStopNear(need.place, passage.stops.first)
    }
    return isUnderground ||
        runs.filter { it.movedTogether }.any { run ->
            val wasSeenThere = run.fixes.any {
                it.atEpochMillis in need.window && it.isNear(need.place, RideLimits.EXIT_RADIUS_METERS)
            }
            val hasLeft = !run.last.isNear(need.place, RideLimits.EXIT_RADIUS_METERS)
            val boarding = unseenStartOf(run, fixes)?.stop
            val boardedUnseen = run.first.atEpochMillis in need.window &&
                boarding != null &&
                isStopNear(need.place, boarding)
            (wasSeenThere && hasLeft) || boardedUnseen
        }
}

private fun VehicleTrack.isStopNear(place: GeoPoint, stop: Int): Boolean =
    stops[stop].location.position.distanceMetersTo(place) <= stationRadius()
