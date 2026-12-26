package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.distanceMetersTo
import kotlin.math.abs

internal enum class Contact { TOGETHER, APART, UNKNOWN }

/**
 * A stretch where the player stayed close to one vehicle.
 *
 * @property fixes the ones taken next to the vehicle.
 * @property separatedAt the first fix away from the vehicle, or null when no separation was seen.
 */
internal class SharedRun(val fixes: List<PlayerFix>, val separatedAt: PlayerFix?) {
    val first: PlayerFix get() = fixes.first()
    val last: PlayerFix get() = fixes.last()

    /** Buses that pass a waiting player are close for a while too, but the player stays put. */
    val movedTogether: Boolean
        get() = fixes.any { it.position.distanceMetersTo(first.position) >= RideLimits.MIN_SHARED_MOVEMENT_METERS }

    /** False when the vehicle or the player could not be seen around the time they separated. */
    val sawSeparation: Boolean
        get() = separatedAt != null &&
            separatedAt.atEpochMillis - last.atEpochMillis <= RideLimits.MAX_SEEN_SEPARATION_MILLIS
}

internal fun VehicleTrack.sharedRuns(fixes: List<PlayerFix>): List<SharedRun> {
    val runs = mutableListOf<SharedRun>()
    var together = mutableListOf<PlayerFix>()
    var apart = mutableListOf<PlayerFix>()
    fixes.forEach { fix ->
        when (contactAt(fix)) {
            Contact.TOGETHER -> {
                together += fix
                apart = mutableListOf()
            }
            Contact.APART -> apart += fix
            Contact.UNKNOWN -> Unit
        }
        if (apart.size == RideLimits.FIXES_TO_SEPARATE && together.isNotEmpty()) {
            runs += SharedRun(together, separatedAt = apart.first())
            together = mutableListOf()
        }
    }
    if (together.isNotEmpty()) runs += SharedRun(together, separatedAt = null)
    return runs
}

internal fun VehicleTrack.contactAt(fix: PlayerFix): Contact {
    val vehiclePosition = positionAt(fix.atEpochMillis) ?: return Contact.UNKNOWN
    val limit = RideLimits.togetherMeters(vehicle.mode) + fix.accuracyAllowance()
    val distance = fix.position.distanceMetersTo(vehiclePosition)
    return when {
        distance <= limit -> Contact.TOGETHER
        distance > limit * 2 -> Contact.APART
        else -> Contact.UNKNOWN
    }
}

/** Average distance to the vehicle, to pick the better of two that count the same **Stops**. */
internal fun VehicleTrack.averageDistance(fixes: List<PlayerFix>): Double = fixes
    .mapNotNull { fix -> positionAt(fix.atEpochMillis)?.distanceMetersTo(fix.position) }
    .takeIf { it.isNotEmpty() }
    ?.average()
    ?: Double.MAX_VALUE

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

/** True when the player slowed down to walking near the **Stop**, instead of driving past it. */
internal fun List<PlayerFix>.showExitOnFoot(stop: GeoPoint, fromMillis: Long): Boolean {
    val afterExit = filter { it.atEpochMillis >= fromMillis }
    return afterExit
        .takeWhile { it.atEpochMillis <= fromMillis + RideLimits.ON_FOOT_WINDOW_MILLIS }
        .filter { it.isNear(stop, RideLimits.EXIT_RADIUS_METERS) }
        .any { from ->
            // Neighboring fixes are too close in time: noise alone can look like driving.
            val to = afterExit.firstOrNull { it.atEpochMillis - from.atEpochMillis >= RideLimits.ON_FOOT_MILLIS }
                ?: afterExit.last()
            to != from && speedBetween(from, to) <= RideLimits.MAX_ON_FOOT_SPEED
        }
}
