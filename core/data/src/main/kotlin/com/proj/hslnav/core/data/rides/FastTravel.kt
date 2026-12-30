package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.distanceMetersTo

/** A stretch where the player moved as fast as a vehicle. */
internal class FastTravel(val startMillis: Long, val endMillis: Long, val meters: Int)

/** Short pauses, such as red lights, do not split a stretch. */
internal fun List<PlayerFix>.fastTravel(): List<FastTravel> {
    val stretches = mutableListOf<MutableList<PlayerFix>>()
    fastSteps().forEach { (from, to) ->
        val current = stretches.lastOrNull()
        val pause = current?.let { from.atEpochMillis - it.last().atEpochMillis }
        if (pause != null && pause <= RideLimits.MAX_TRAVEL_PAUSE_MILLIS) {
            current += to
        } else {
            stretches += mutableListOf(from, to)
        }
    }
    return stretches
        .map { fixes ->
            FastTravel(
                startMillis = fixes.first().atEpochMillis,
                endMillis = fixes.last().atEpochMillis,
                meters = fixes.maxOf { it.position.distanceMetersTo(fixes.first().position) },
            )
        }
        .filter { it.meters >= RideLimits.MIN_TRAVEL_METERS }
}

/** When the player last moved as fast as a vehicle, on a **Ride** or not. Null when they never did. */
internal fun RideLog.lastFastTravelAtMillis(): Long? = fixes
    .filter { it.accuracyMeters <= RideLimits.MAX_ACCURACY_METERS }
    .sortedBy(PlayerFix::atEpochMillis)
    .fastTravel()
    .maxOfOrNull(FastTravel::endMillis)

/** Compares fixes some time apart, because a jump between two neighbors can be GPS noise. */
private fun List<PlayerFix>.fastSteps(): List<Pair<PlayerFix, PlayerFix>> {
    var next = 0
    return mapIndexedNotNull { index, from ->
        while (next < size && this[next].atEpochMillis - from.atEpochMillis < RideLimits.TRAVEL_WINDOW_MILLIS) next++
        getOrNull(next)
            ?.takeIf { next > index && from.leastSpeedTo(it) >= RideLimits.MIN_TRAVEL_SPEED }
            ?.let { from to it }
    }
}
