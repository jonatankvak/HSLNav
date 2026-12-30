package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop

/** Builds the results for one vehicle. */
internal class CandidateFactory(private val track: VehicleTrack) {
    /** @param visits when the player was seen at **Stops** where the vehicle was not. */
    fun accepted(
        range: IntRange,
        start: PlayerFix,
        end: PlayerFix,
        status: RideStatus,
        visits: Map<Int, Long> = emptyMap(),
    ): RideCandidate.Accepted {
        val times = visitTimes(range, start.atEpochMillis, end.atEpochMillis, visits)
        val left = track.leftAtMillis(range.first)?.takeIf { it >= times.first() } ?: times.first()
        val arrived = if (status == RideStatus.VERIFIED) times.last() else end.atEpochMillis
        return RideCandidate.Accepted(
            ride = Ride(track.vehicle, range.zip(times) { index, time -> RideStop(track.stops[index], time) }),
            status = status,
            window = start.atEpochMillis..maxOf(end.atEpochMillis, times.last()),
            onBoard = minOf(left, arrived)..arrived,
            mismatch = 0.0,
        )
    }

    fun underground(passage: MetroPassage): RideCandidate {
        val arrival = track.reachedAtMillis(passage.stops.last) ?: passage.exit.atEpochMillis
        val wait = passage.exit.atEpochMillis - arrival
        // Several trains can fit. The player most likely took the last one before coming out.
        val mismatch = if (wait >= 0) wait else RideLimits.MAX_WALK_OUT_MILLIS - wait
        return accepted(passage.stops, passage.entry, passage.exit, RideStatus.VERIFIED)
            // Only the player's own times are certain while several trains fit.
            .copy(
                mismatch = mismatch.toDouble(),
                onBoard = passage.entry.atEpochMillis..passage.exit.atEpochMillis,
            )
    }

    fun rejected(run: SharedRun, reason: RideRejectionReason) = RideCandidate.Rejected(
        RejectedRide(track.vehicle, reason, run.first.atEpochMillis, run.last.atEpochMillis),
    )

    fun noLaterStop(run: SharedRun) = rejected(run, RideRejectionReason.NO_LATER_STOP)

    fun unsettled(run: SharedRun, log: RideLog) =
        RideCandidate.Unsettled(run.first.atEpochMillis..maxOf(run.last.atEpochMillis, log.nowEpochMillis))

    /** Stops nobody saw get a time between their neighbors. */
    private fun visitTimes(range: IntRange, start: Long, end: Long, visits: Map<Int, Long>): List<Long> {
        val known = range.associateWith { visits[it] ?: track.arrivalSeenAt(it) }
        val times = mutableListOf<Long>()
        range.forEach { index ->
            val earliest = times.lastOrNull() ?: start
            val time = known.getValue(index) ?: run {
                val nextKnown = (index..range.last).firstOrNull { known[it] != null }
                val nextTime = nextKnown?.let(known::get) ?: end
                val steps = (nextKnown ?: range.last) - index + 1
                if (index == range.first) earliest else earliest + (nextTime - earliest) / steps
            }
            times += maxOf(time, earliest)
        }
        return times
    }
}
