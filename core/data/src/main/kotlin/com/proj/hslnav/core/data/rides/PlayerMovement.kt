package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.distanceMetersTo
import kotlin.math.abs

internal fun List<PlayerFix>.reachRideSpeed(): Boolean {
    var next = 0
    return indices.any { index ->
        val from = this[index]
        while (next < size && this[next].atEpochMillis - from.atEpochMillis < RideLimits.RIDE_SPEED_MILLIS) next++
        val to = getOrNull(next)
        to != null && from.leastSpeedTo(to) >= RideLimits.MIN_RIDE_SPEED
    }
}

internal fun PlayerFix.accuracyAllowance(): Int =
    accuracyMeters.toInt().coerceAtMost(RideLimits.MAX_ACCURACY_ALLOWANCE_METERS)

internal fun PlayerFix.isNear(place: GeoPoint, radiusMeters: Int): Boolean =
    position.distanceMetersTo(place) <= radiusMeters + accuracyAllowance()

/** In meters per second. */
internal fun speedBetween(from: PlayerFix, to: PlayerFix): Double {
    val seconds = abs(to.atEpochMillis - from.atEpochMillis) / 1_000.0
    val meters = from.position.distanceMetersTo(to.position)
    return if (seconds == 0.0) 0.0 else meters / seconds
}

/** Inaccurate fixes of someone standing still jump around, so their accuracy is taken off. */
internal fun PlayerFix.leastMetersTo(other: PlayerFix): Float =
    position.distanceMetersTo(other.position) - maxOf(accuracyMeters, other.accuracyMeters)

/** In meters per second. */
internal fun PlayerFix.leastSpeedTo(later: PlayerFix): Double =
    leastMetersTo(later) / ((later.atEpochMillis - atEpochMillis) / 1_000.0)
