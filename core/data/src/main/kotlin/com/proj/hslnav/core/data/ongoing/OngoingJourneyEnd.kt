package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.FastTravel
import com.proj.hslnav.core.data.rides.RideLimits
import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.data.rides.fastTravel
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RideStatus

/** From `docs/adr/0004-ride-based-journeys.md`. */
internal const val IDLE_END_MILLIS = 15 * 60_000L

/** For players who tapped Start and never got on a vehicle. */
internal const val NO_RIDE_END_MILLIS = 60 * 60_000L

/** Even when the player cannot be followed, no HSL ride stays unseen for this long. */
internal const val MAX_IDLE_MILLIS = 60 * 60_000L

/** Underground, locations stop arriving. */
private const val MIN_UNSEEN_MILLIS = 2 * 60_000L

internal val MatchedRide.endedAtEpochMillis: Long
    get() = options.maxOf { it.exitStop.visitedAtEpochMillis }

/**
 * True about 15 minutes after the last **Ride**. Any other fast travel also delays the end: it may
 * be a ride that was not recognized, and ending then would lose the rides after it. Time without a
 * location or without **Live Vehicles** does not count either.
 */
internal fun RideLog.endsByItself(matches: RideMatches, startedAtMillis: Long): Boolean {
    if (matches.rides.any { it.status == RideStatus.ONGOING }) return false
    val lastRideEnd = matches.rides.maxOfOrNull(MatchedRide::endedAtEpochMillis)
    val lastActive = maxOf(lastRideEnd ?: startedAtMillis, lastTravelMillis() ?: startedAtMillis)
    val mayBeOnBoard = matches.vehiclesToFollow.isNotEmpty()
    return if (lastRideEnd == null) {
        !mayBeOnBoard && nowEpochMillis - lastActive >= NO_RIDE_END_MILLIS
    } else {
        nowEpochMillis - lastActive >= MAX_IDLE_MILLIS ||
            (!mayBeOnBoard && nowEpochMillis - lastUnseenMillis(lastActive) >= IDLE_END_MILLIS)
    }
}

private fun RideLog.lastTravelMillis(): Long? = fixes
    .filter { it.accuracyMeters <= RideLimits.MAX_ACCURACY_METERS }
    .fastTravel()
    .maxOfOrNull(FastTravel::endMillis)

private fun RideLog.lastUnseenMillis(sinceMillis: Long): Long {
    val times = listOf(sinceMillis) +
        fixes.map { it.atEpochMillis }.filter { it > sinceMillis }.sorted() +
        nowEpochMillis
    val lastGapEnd = times.zipWithNext().lastOrNull { (from, to) -> to - from >= MIN_UNSEEN_MILLIS }?.second
    val lastOfflineEnd = offlinePeriods.maxOfOrNull { it.endedAtEpochMillis ?: nowEpochMillis }
    return maxOf(lastGapEnd ?: sinceMillis, lastOfflineEnd ?: sinceMillis)
}
