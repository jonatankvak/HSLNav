package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.GeoPoint
import kotlin.math.cos
import kotlin.math.hypot

/** Faster than any HSL vehicle. */
private const val MAX_PATH_SPEED = 50.0

/** Turning around takes time, so nobody goes somewhere and comes back this fast. */
private const val MAX_DETOUR_SPEED = 20.0

/** After this long somewhere else, the player really was there. */
private const val MAX_DETOUR_MILLIS = 60_000L
private const val MAX_DETOUR_STEPS = 30

/** Leaving out more steps needs a clearer reason, or right places next to wrong ones would go too. */
private const val EXTRA_STEP_METERS = 10.0

/** Leaving out a step has to avoid at least this much impossible distance. */
private const val STEP_COST_METERS = 100.0

/** How many wrong steps in a row can be left out. */
private const val MAX_WRONG_STEPS = 40
private const val METERS_PER_DEGREE = 111_195.0

/** @property isCertain true for a place that needs no check, because other evidence confirms it. */
internal data class PathStep(
    val position: GeoPoint,
    val atEpochMillis: Long,
    val accuracyMeters: Float,
    val isCertain: Boolean = false,
)

/** Leaves out places that the ones before and after them show to be wrong. The steps are in time order. */
internal fun List<PathStep>.withoutStrayPlaces(): List<PathStep> {
    val origin = firstOrNull()?.position ?: return this
    return map { it.placeFrom(origin) }.withoutDetours().withoutJumps().map(Place::step)
}

/** On a flat map, because comparing many places on the globe is slow. */
private class Place(val step: PathStep, val east: Double, val north: Double) {
    fun metersTo(other: Place): Double = hypot(other.east - east, other.north - north)

    fun secondsTo(later: Place): Double = (later.step.atEpochMillis - step.atEpochMillis) / 1_000.0

    /** How much further it is than the player could have come. */
    fun impossibleMetersTo(later: Place): Double {
        val least = metersTo(later) - step.accuracyMeters - later.step.accuracyMeters
        return (least - secondsTo(later) * MAX_PATH_SPEED).coerceAtLeast(0.0)
    }
}

private fun PathStep.placeFrom(origin: GeoPoint) = Place(
    step = this,
    east = (position.longitude - origin.longitude) * METERS_PER_DEGREE * cos(Math.toRadians(origin.latitude)),
    north = (position.latitude - origin.latitude) * METERS_PER_DEGREE,
)

private class Detour(val steps: IntRange, val meters: Double)

/** The most impossible detours go first, because they also make right places next to them look wrong. */
private fun List<Place>.withoutDetours(): List<Place> {
    var places = this
    do {
        val before = places.size
        places = places.withoutWorstDetours()
    } while (places.size < before)
    return places
}

private fun List<Place>.withoutWorstDetours(): List<Place> {
    val worstFirst = (1 until lastIndex)
        .flatMap { start -> (start..minOf(start + MAX_DETOUR_STEPS, size - 1) - 1).map { start..it } }
        .map { Detour(it, detourMeters(it.first, it.last) - it.count() * EXTRA_STEP_METERS) }
        .filter { it.meters > 0 }
        .sortedByDescending(Detour::meters)
    if (worstFirst.isEmpty()) return this
    val isUsed = BooleanArray(size)
    val isStray = BooleanArray(size)
    worstFirst.forEach { detour ->
        // The places around a detour must stay, because they show that it is one.
        val around = detour.steps.first - 1..detour.steps.last + 1
        if (around.none { isUsed[it] }) {
            around.forEach { isUsed[it] = true }
            detour.steps.forEach { isStray[it] = true }
        }
    }
    return filterIndexed { index, _ -> !isStray[index] }
}

/** The impossible part of going to the places from [start] to [last] and back on the way, or 0 when it is possible. */
private fun List<Place>.detourMeters(start: Int, last: Int): Double {
    val isShort = this[last].step.atEpochMillis - this[start].step.atEpochMillis <= MAX_DETOUR_MILLIS
    if (!isShort || (start..last).any { this[it].step.isCertain }) return 0.0
    val from = this[start - 1]
    val to = this[last + 1]
    // A wrong part can still move along with the player, which is no detour.
    val onTheWay = (from.metersTo(to) - this[start].metersTo(this[last])).coerceAtLeast(0.0)
    val meters = from.metersTo(this[start]) + this[last].metersTo(to) - onTheWay
    val seconds = from.secondsTo(this[start]) + this[last].secondsTo(to)
    val inaccuracy = this[start].step.accuracyMeters + this[last].step.accuracyMeters
    return (meters - inaccuracy - seconds * MAX_DETOUR_SPEED).coerceAtLeast(0.0)
}

/**
 * Keeps the steps that need the least impossible distance between them, and leaves out as few as
 * possible. This also finds a wrong start or end, which has right places on one side only.
 */
private fun List<Place>.withoutJumps(): List<Place> {
    val costs = DoubleArray(size)
    val previous = IntArray(size) { -1 }
    val firstCertain = indexOfFirst { it.step.isCertain }.takeIf { it >= 0 } ?: lastIndex
    for (index in indices) {
        costs[index] = if (index <= firstCertain) index * STEP_COST_METERS else Double.MAX_VALUE
        for (from in index - 1 downTo maxOf(0, index - 1 - MAX_WRONG_STEPS)) {
            val skipped = (index - from - 1) * STEP_COST_METERS
            val cost = costs[from] + skipped + this[from].impossibleMetersTo(this[index])
            if (cost < costs[index]) {
                costs[index] = cost
                previous[index] = from
            }
            if (this[from].step.isCertain) break
        }
    }
    val firstPossibleEnd = indexOfLast { it.step.isCertain }.coerceAtLeast(0)
    val end = (firstPossibleEnd..lastIndex).minBy { costs[it] + (lastIndex - it) * STEP_COST_METERS }
    return generateSequence(end) { previous[it].takeIf { from -> from >= 0 } }.map(::get).toList().asReversed()
}
