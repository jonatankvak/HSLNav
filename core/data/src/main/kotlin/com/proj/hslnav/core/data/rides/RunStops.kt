package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.distanceMetersTo

/** The last **Stop** the vehicle had reached when the player was last seen next to it. */
internal fun VehicleTrack.stopReachedBy(run: SharedRun): Int = reachedStopAt(run.last.atEpochMillis) ?: -1

/** Doors can open just before the stop, while the feed still counts the one before. */
internal fun VehicleTrack.exitStopNear(run: SharedRun): Int? {
    val reached = stopReachedBy(run)
    return listOf(reached, reached + 1)
        .filter { it in stops.indices && run.last.isNear(stops[it].location.position, RideLimits.EXIT_RADIUS_METERS) }
        .minByOrNull { run.last.position.distanceMetersTo(stops[it].location.position) }
}

/** Nobody can get off between stops, so a vehicle seen moving on still had the player on board. */
internal fun VehicleTrack.confirmedStop(run: SharedRun): Int? {
    val reached = stopReachedBy(run)
    val isAtStop = isAtStopAt(run.last.atEpochMillis) || isAtStop(run.last, reached)
    return when {
        isAtStop -> reached
        reachedAtMillis(reached + 1) != null -> reached + 1
        else -> null
    }
}

/** Null when the ride began where the player and the vehicle were first seen together. */
internal fun VehicleTrack.unseenStartOf(run: SharedRun, fixes: List<PlayerFix>): UnseenPart? {
    val lastBefore = fixes.lastOrNull { it.atEpochMillis < run.first.atEpochMillis }
        ?.takeIf { wasPlayerLostBetween(it, run.first) && isReportedAround(it.atEpochMillis) }
        ?: return followBackFrom(run, fixes)
    return boardingDuringGap(lastBefore, run.first)?.let {
        UnseenPart(it, lastBefore, isContradicted = false, visits = emptyMap())
    }
}

private fun VehicleTrack.followBackFrom(run: SharedRun, fixes: List<PlayerFix>): UnseenPart? {
    val before = unseenBefore(run, fixes)
    val reached = reachedStopAt(run.first.atEpochMillis) ?: points.first().reachedStop
    if (before.isEmpty() || reached == null) return null
    // Going back in time, the first stop to look for is the last one the vehicle had reached.
    val isAtStop = isAtStop(run.first, reached)
    val from = if (isAtStop) reached else reached + 1
    return followStops(from, listOf(run.first) + before, isBackward = true)
        .takeIf { isAtStop || it.visits.isNotEmpty() }
}
