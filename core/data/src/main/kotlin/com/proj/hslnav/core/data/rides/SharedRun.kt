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
 * @property haltedTogether false when the player kept moving while the vehicle stood still, like a cyclist.
 */
internal class SharedRun(
    val fixes: List<PlayerFix>,
    val separatedAt: PlayerFix?,
    private val haltedTogether: (List<PlayerFix>) -> Boolean,
) {
    val first: PlayerFix get() = fixes.first()
    val last: PlayerFix get() = fixes.last()

    /** Buses that pass a waiting player are close for a while too, and joggers keep up with slow trams. */
    val movedTogether: Boolean by lazy {
        fixes.any { it.position.distanceMetersTo(first.position) >= RideLimits.MIN_SHARED_MOVEMENT_METERS } &&
            fixes.reachRideSpeed() &&
            haltedTogether(fixes)
    }

    fun joinedWith(next: SharedRun) = SharedRun(fixes + next.fixes, next.separatedAt, haltedTogether)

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
            runs += SharedRun(together, separatedAt = apart.first(), ::haltedWith)
            together = mutableListOf()
        }
    }
    if (together.isNotEmpty()) runs += SharedRun(together, separatedAt = null, ::haltedWith)
    return runs.joinAcrossStrayFixes()
}

/** Most halts have to match, because a player can hurry to the door or to the next vehicle. */
private fun VehicleTrack.haltedWith(fixes: List<PlayerFix>): Boolean {
    var next = 0
    val stoodStill = fixes.mapNotNull { from ->
        while (next < fixes.size && fixes[next].atEpochMillis - from.atEpochMillis < RideLimits.STANDING_MILLIS) next++
        fixes.getOrNull(next)?.takeIf { hasHalted(from.atEpochMillis, it.atEpochMillis) }?.let { to ->
            val noise = maxOf(from.accuracyMeters, to.accuracyMeters)
            from.position.distanceMetersTo(to.position) - noise <= RideLimits.MAX_MOVEMENT_WHILE_HALTED_METERS
        }
    }
    // The player may arrive on another vehicle while this one already waits.
    val sinceFirstStop = stoodStill.dropWhile { !it }
    return stoodStill.isEmpty() ||
        (sinceFirstStop.isNotEmpty() && sinceFirstStop.count { !it } * 2 <= sinceFirstStop.size)
}

private fun VehicleTrack.hasHalted(fromMillis: Long, toMillis: Long): Boolean {
    val from = positionAt(fromMillis)
    val to = positionAt(toMillis)
    return from != null && to != null && from.distanceMetersTo(to) <= RideLimits.VEHICLE_HALTS_METERS
}

private fun List<SharedRun>.joinAcrossStrayFixes(): List<SharedRun> = fold(emptyList()) { joined, run ->
    val previous = joined.lastOrNull()
    val isSameRide = previous != null &&
        run.first.atEpochMillis - previous.last.atEpochMillis <= RideLimits.MAX_STRAY_MILLIS
    if (previous != null && isSameRide) {
        joined.dropLast(1) + previous.joinedWith(run)
    } else {
        joined + run
    }
}

/** Inaccurate fixes of someone standing still jump around, so their accuracy is taken off. */
internal fun List<PlayerFix>.reachRideSpeed(): Boolean {
    var next = 0
    return indices.any { index ->
        val from = this[index]
        while (next < size && this[next].atEpochMillis - from.atEpochMillis < RideLimits.RIDE_SPEED_MILLIS) next++
        val to = getOrNull(next)
        to != null &&
            run {
                val noise = maxOf(from.accuracyMeters, to.accuracyMeters)
                val seconds = (to.atEpochMillis - from.atEpochMillis) / 1_000.0
                (from.position.distanceMetersTo(to.position) - noise) / seconds >= RideLimits.MIN_RIDE_SPEED
            }
    }
}

internal fun VehicleTrack.contactAt(fix: PlayerFix): Contact {
    val vehiclePosition = positionAt(fix.atEpochMillis) ?: return Contact.UNKNOWN
    val limit = RideLimits.togetherMeters(vehicle.mode) + fix.accuracyAllowance()
    val distance = fix.position.distanceMetersTo(vehiclePosition)
    return when {
        distance <= limit -> Contact.TOGETHER
        // Past its last report, a fast vehicle may have moved on with the player.
        distance > limit * 2 && isReportedAround(fix.atEpochMillis) -> Contact.APART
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
