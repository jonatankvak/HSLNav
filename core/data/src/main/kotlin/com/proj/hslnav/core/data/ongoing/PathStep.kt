package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.distanceMetersTo

/** Faster than any HSL vehicle, so one of the two places is wrong. */
private const val MAX_PATH_SPEED = 50.0

/** Turning around takes time, so nobody is back where they were this fast. */
private const val MAX_RETURN_SPEED = 15.0

/** After this long somewhere else, the player really was there. */
private const val MAX_STRAY_MILLIS = 60_000L

/** Places this close together are never stray, only inaccurate. */
private const val MIN_STRAY_METERS = 100

/** A phone can start with an old location. After this long, it has settled. */
private const val MAX_WRONG_START_MILLIS = 30_000L

/** @property isCertain true for a place that needs no check, because other evidence confirms it. */
internal data class PathStep(
    val position: GeoPoint,
    val atEpochMillis: Long,
    val accuracyMeters: Float,
    val isCertain: Boolean = false,
)

/**
 * Leaves out places that the ones around them show to be wrong. The steps are in time order. Each
 * one is compared with the last that was right, even when that was in the same place.
 */
internal fun List<PathStep>.withoutStrayPlaces(): List<PathStep> {
    val start = wrongStartSize()
    val kept = mutableListOf<PathStep>()
    for (index in start..lastIndex) {
        val step = this[index]
        val last = kept.lastOrNull()
        val isRight = last == null || step.isCertain || (last.canLeadTo(step) && !isLeftAtOnce(index, last))
        if (isRight) kept += step
    }
    return kept
}

/** How many steps at the start are wrong, because more of the next ones agree on another place. */
private fun List<PathStep>.wrongStartSize(): Int {
    var start = 0
    var jump = nextJumpAfter(start)
    while (jump < size && isWrongStart(start, jump)) {
        start = jump
        jump = nextJumpAfter(start)
    }
    return start
}

private fun List<PathStep>.isWrongStart(start: Int, jump: Int): Boolean =
    this[jump].atEpochMillis - this[start].atEpochMillis <= MAX_WRONG_START_MILLIS &&
        subList(start, jump).none(PathStep::isCertain) &&
        nextJumpAfter(jump) - jump > jump - start

/** The first step that cannot be reached from the one before it, or the size when there is none. */
private fun List<PathStep>.nextJumpAfter(start: Int): Int =
    (start + 1..lastIndex).firstOrNull { !this[it - 1].canLeadTo(this[it]) } ?: size

/** True when the player is soon back at [last], and faster than they could have come back. */
private fun List<PathStep>.isLeftAtOnce(index: Int, last: PathStep): Boolean {
    if (last.leastMetersTo(this[index]) < MIN_STRAY_METERS) return false
    val back = (index + 1..lastIndex)
        .takeWhile { this[it].atEpochMillis - this[index].atEpochMillis <= MAX_STRAY_MILLIS }
        .firstOrNull { last.leastMetersTo(this[it]) < MIN_STRAY_METERS }
    return back != null && !this[back - 1].canLeadTo(this[back], MAX_RETURN_SPEED)
}

private fun PathStep.canLeadTo(next: PathStep, maxSpeed: Double = MAX_PATH_SPEED): Boolean =
    leastMetersTo(next) <= (next.atEpochMillis - atEpochMillis) / 1_000.0 * maxSpeed

private fun PathStep.leastMetersTo(other: PathStep): Double =
    (position.distanceMetersTo(other.position) - accuracyMeters - other.accuracyMeters).toDouble().coerceAtLeast(0.0)
