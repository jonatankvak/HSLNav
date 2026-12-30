package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.PlayerFix

/** How sure it is that the player got off at a **Stop**. */
internal enum class ExitProof {
    PROVEN,

    /** The player left the **Stop** fast, which only fits when another vehicle took them on. */
    NEEDS_ONWARD_RIDE,

    NONE,
}

/**
 * Decides whether the player got off at a **Stop**. A car can stay beside a vehicle and separate
 * from it at a **Stop** too, but it does not slow down there.
 */
internal class ExitCheck(private val track: VehicleTrack, private val fixes: List<PlayerFix>) {
    /** The vehicle and the player were seen moving apart. */
    fun whenSeen(run: SharedRun, stop: Int): ExitProof {
        val place = track.stops[stop].location.position
        val wasSlow = slowsDownAt(place, fromMillis = arrivalAt(stop, run.last), untilMillis = run.last.atEpochMillis)
        val stayedBehind = run.separatedAt?.isNear(place, RideLimits.STOP_RADIUS_METERS) == true
        return when {
            staysOnFoot(place, (track.lastFixAt(place, run) ?: run.last).atEpochMillis) -> ExitProof.PROVEN
            wasSlow && (stayedBehind || stop == track.stops.lastIndex) -> ExitProof.PROVEN
            else -> ExitProof.NEEDS_ONWARD_RIDE
        }
    }

    /** The player reached the **Stop** at [arrival], away from the vehicle's reported positions. */
    fun whenUnseen(stop: Int, arrival: PlayerFix): ExitProof {
        val place = track.stops.getOrNull(stop)?.location?.position ?: return ExitProof.NONE
        val fromMillis = arrivalAt(stop, arrival)
        val isProven = arrival.isNear(place, RideLimits.EXIT_RADIUS_METERS) &&
            (
                slowsDownAt(place, fromMillis, arrival.atEpochMillis) ||
                    staysToTheEnd(stop, arrival) ||
                    isLastBeforeGap(arrival)
                )
        return if (isProven) ExitProof.PROVEN else ExitProof.NONE
    }

    /** Finish can be tapped while stepping off, before it shows that the player stays there. */
    private fun staysToTheEnd(stop: Int, arrival: PlayerFix): Boolean =
        fixes.filter { it.atEpochMillis >= arrival.atEpochMillis }.all { track.isAtStop(it, stop) }

    /** The player came back at [next], after the phone had no location around the exit. */
    fun afterGap(last: PlayerFix, exit: ExitDuringGap, next: PlayerFix): ExitProof {
        val wasLostAtStop = track.isAtStop(last, exit.stop) && isSignalGap(last, next)
        val isProven =
            exit.isInWalkingRange || (wasLostAtStop && !track.isNearLaterStop(next.position, exit.stop))
        return if (isProven) ExitProof.PROVEN else ExitProof.NEEDS_ONWARD_RIDE
    }

    /** A vehicle can halt too, so every moment counts, not the average. */
    fun continuesOnFoot(from: PlayerFix): Boolean {
        val after = fixes.filter { it.atEpochMillis >= from.atEpochMillis }
        return after.takeWhile { it.atEpochMillis - from.atEpochMillis <= RideLimits.ON_FOOT_MILLIS }.all { one ->
            val other = after.firstOrNull { it.atEpochMillis - one.atEpochMillis >= RideLimits.STANDING_MILLIS }
            other == null || speedBetween(one, other) <= RideLimits.MAX_ON_FOOT_SPEED
        }
    }

    /** With no location afterwards, nothing suggests that the player stayed on board. */
    fun isLastBeforeGap(fix: PlayerFix): Boolean {
        val next = fixes.firstOrNull { it.atEpochMillis > fix.atEpochMillis }
        return next == null || isSignalGap(fix, next)
    }

    private fun arrivalAt(stop: Int, fix: PlayerFix): Long =
        minOf(track.reachedAtMillis(stop) ?: fix.atEpochMillis, fix.atEpochMillis)

    private fun slowsDownAt(place: GeoPoint, fromMillis: Long, untilMillis: Long): Boolean =
        isSlow(
            place,
            fromMillis..untilMillis + RideLimits.ON_FOOT_WINDOW_MILLIS,
            RideLimits.STANDING_MILLIS,
            RideLimits.MAX_STANDING_SPEED,
        )

    private fun staysOnFoot(place: GeoPoint, fromMillis: Long): Boolean =
        isSlow(
            place,
            fromMillis..fromMillis + RideLimits.ON_FOOT_WINDOW_MILLIS,
            RideLimits.ON_FOOT_MILLIS,
            RideLimits.MAX_ON_FOOT_SPEED,
        )

    /** Compares fixes [overMillis] apart: between neighbors, noise alone can look like driving. */
    private fun isSlow(place: GeoPoint, window: LongRange, overMillis: Long, maxSpeed: Double): Boolean {
        val after = fixes.filter { it.atEpochMillis >= window.first }
        return after
            .filter { it.atEpochMillis <= window.last && it.isNear(place, RideLimits.EXIT_RADIUS_METERS) }
            .any { from ->
                val to = after.firstOrNull { it.atEpochMillis - from.atEpochMillis >= overMillis }
                to != null && speedBetween(from, to) <= maxSpeed
            }
    }
}
