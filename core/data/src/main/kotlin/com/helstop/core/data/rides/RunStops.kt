package com.helstop.core.data.rides

import com.helstop.core.model.GeoPoint
import com.helstop.core.model.PlayerFix
import com.helstop.core.model.TransitMode
import com.helstop.core.model.distanceMetersTo

/** The last **Stop** the vehicle had reached when the player was last seen next to it. */
internal fun VehicleTrack.stopReachedBy(run: SharedRun): Int = stopReachedBy(run.last)

private fun VehicleTrack.stopReachedBy(fix: PlayerFix): Int = reachedStopAt(fix.atEpochMillis) ?: -1

/** Doors can open just before the stop, while the feed still counts the one before. */
internal fun VehicleTrack.exitStopNear(run: SharedRun): Int? {
    val reached = stopReachedBy(run)
    return listOf(reached, reached + 1)
        .filter { it in stops.indices && lastFixAt(stops[it].location.position, run) != null }
        .minByOrNull { run.last.position.distanceMetersTo(stops[it].location.position) }
}

/** A long train is still next to the player for a while after they left the platform. */
internal fun VehicleTrack.lastFixAt(place: GeoPoint, run: SharedRun): PlayerFix? {
    val lookBack = when (vehicle.mode) {
        TransitMode.METRO, TransitMode.COMMUTER_RAIL -> RideLimits.ON_FOOT_WINDOW_MILLIS
        else -> 0L
    }
    return run.fixes.lastOrNull {
        it.isNear(place, RideLimits.EXIT_RADIUS_METERS) && run.last.atEpochMillis - it.atEpochMillis <= lookBack
    }
}

/** The player stood at a **Stop** and later at another one, each time while the vehicle was there. */
internal fun VehicleTrack.stoodAtTwoStops(run: SharedRun, fixes: List<PlayerFix>): Boolean = run.fixes
    .filter { fix -> isAtStopAt(fix.atEpochMillis) && fixes.standStillAround(fix) }
    .mapNotNull { fix -> reachedStopAt(fix.atEpochMillis)?.takeIf { isAtStop(fix, it) } }
    .distinct()
    .size > 1

private fun List<PlayerFix>.standStillAround(fix: PlayerFix): Boolean {
    val before = lastOrNull { fix.atEpochMillis - it.atEpochMillis >= RideLimits.STANDING_MILLIS }
    val after = firstOrNull { it.atEpochMillis - fix.atEpochMillis >= RideLimits.STANDING_MILLIS }
    return listOfNotNull(before, after).any { speedBetween(fix, it) <= RideLimits.MAX_SPEED_WHILE_HALTED }
}

/**
 * Where a player who was last seen next to the vehicle at [last] can have got off. Nobody can get off between
 * stops, so a vehicle seen moving on still had the player on board.
 */
internal fun VehicleTrack.confirmedStop(last: PlayerFix): Int? {
    val reached = stopReachedBy(last)
    val isAtStop = isAtStopAt(last.atEpochMillis) || isAtStop(last, reached)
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
