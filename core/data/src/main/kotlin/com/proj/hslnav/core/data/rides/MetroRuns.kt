package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.TransitMode

/**
 * In a tunnel the phone can keep reporting a station the train already left, which looks like
 * getting off there. Being next to the same train again later proves that the player never did.
 */
internal fun List<SharedRun>.joinWhereStillOnTrain(track: VehicleTrack, fixes: List<PlayerFix>): List<SharedRun> {
    if (track.vehicle.mode != TransitMode.METRO) return this
    return foldRight(emptyList<SharedRun>()) { run, later ->
        val next = later.firstOrNull()
        if (next != null && track.keptPlayerBetween(run, next, fixes)) {
            listOf(run.joinedKeepingParts(next)) + later.drop(1)
        } else {
            listOf(run) + later
        }
    }.map { track.withoutWrongStart(it, fixes) }
}

/** Before a **Ride**, the phone can briefly report an earlier station, just when the train is there. */
private fun VehicleTrack.withoutWrongStart(joined: SharedRun, fixes: List<PlayerFix>): SharedRun {
    val wrong = joined.parts.zipWithNext()
        .takeWhile { (run, next) -> !run.movedTogether && isWrongPlace(run, next, fixes) }
        .size
    return if (wrong == 0) joined else joined.parts.drop(wrong).reduceRight(SharedRun::joinedKeepingParts)
}

/**
 * True when the phone jumped to the station of this [run], or from there to a place without the
 * train, or when the player already was where the [next] run starts.
 */
private fun VehicleTrack.isWrongPlace(run: SharedRun, next: SharedRun, fixes: List<PlayerFix>): Boolean {
    fun isElsewhere(fix: PlayerFix) = !fix.isNear(run.first.position, RideLimits.METRO_STATION_RADIUS_METERS)
    val before = fixes.lastOrNull { it.atEpochMillis < run.first.atEpochMillis && isElsewhere(it) }
    val arrival = before?.let { from -> fixes.first { it.atEpochMillis > from.atEpochMillis } }
    val after = fixes.firstOrNull { it.atEpochMillis > run.last.atEpochMillis && isElsewhere(it) }
    val departure = after?.let { to -> fixes.last { it.atEpochMillis < to.atEpochMillis } }
    val jumpedThere = before != null && arrival != null && before.leastSpeedTo(arrival) > RideLimits.MAX_METRO_SPEED
    val jumpedAway = departure != null && after != null && departure.leastSpeedTo(after) > RideLimits.MAX_METRO_SPEED
    val wasAtNext = before?.isNear(next.first.position, RideLimits.METRO_STATION_RADIUS_METERS) == true
    return wasAtNext || jumpedThere || (jumpedAway && after?.let(::contactAt) == Contact.APART)
}

private fun VehicleTrack.keptPlayerBetween(run: SharedRun, next: SharedRun, fixes: List<PlayerFix>): Boolean {
    // Stray fixes can land on the next station while the train is there. Then the player is
    // suddenly somewhere else, instead of leaving that station or riding on.
    val isSeenAgain = next.last.atEpochMillis - next.first.atEpochMillis >= RideLimits.STANDING_MILLIS
    val afterwards = fixes.firstOrNull { it.atEpochMillis > next.last.atEpochMillis }
    // Stations can be so close that a place between them is near both.
    val endsThere = afterwards == null ||
        (
            afterwards.isNear(next.last.position, RideLimits.METRO_STATION_RADIUS_METERS) &&
                afterwards.leastMetersTo(next.last) <= afterwards.leastMetersTo(run.last)
            )
    return isSeenAgain &&
        (next.movedTogether || endsThere) &&
        !wasLeftBetween(run.last.atEpochMillis, next.first.atEpochMillis, fixes)
}

/** In a tunnel, only the train's next positions can tell whether an apparent exit was one. */
internal fun VehicleTrack.mayStillCarryAfter(
    runs: List<SharedRun>,
    fixes: List<PlayerFix>,
    nowMillis: Long,
): Boolean {
    val lastMillis = runs.lastOrNull(SharedRun::movedTogether)?.last?.atEpochMillis
    return vehicle.mode == TransitMode.METRO &&
        lastMillis != null &&
        nowMillis - lastMillis <= RideLimits.UNSEEN_ONGOING_MILLIS &&
        !wasLeftBetween(lastMillis, nowMillis, fixes)
}

/** Only accurate fixes away from the train, or from its line while it is not seen, show that the player left it. */
internal fun VehicleTrack.wasLeftBetween(startMillis: Long, endMillis: Long, fixes: List<PlayerFix>): Boolean = fixes
    .filter { it.atEpochMillis in startMillis..endMillis }
    .count { fix ->
        fix.accuracyMeters <= RideLimits.MAX_TRUSTED_ACCURACY_METERS &&
            (contactAt(fix) == Contact.APART || (!isReportedAround(fix.atEpochMillis) && isAwayFromLine(fix)))
    } >= RideLimits.FIXES_TO_SEPARATE

/** The way between two **Stops** is not known, so it can be some way from the straight line. */
private fun VehicleTrack.isAwayFromLine(fix: PlayerFix): Boolean = stops.size > 1 &&
    stops.zipWithNext().none { (from, to) ->
        fix.metersToLine(from.location.position, to.location.position) <=
            RideLimits.SAME_LINE_METERS + fix.accuracyAllowance()
    }
