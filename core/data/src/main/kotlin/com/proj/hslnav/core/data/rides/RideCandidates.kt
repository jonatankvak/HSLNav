package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.distanceMetersTo

/** What one vehicle's track says about a stretch of the player's travel. */
internal sealed interface RideCandidate {
    /** @property mismatch lower is better, to choose between vehicles that count the same **Stops**. */
    data class Accepted(
        val ride: Ride,
        val status: RideStatus,
        val startMillis: Long,
        val endMillis: Long,
        val mismatch: Double,
    ) : RideCandidate

    data class Rejected(val ride: RejectedRide) : RideCandidate
}

/** Checks one vehicle's track against the player's usable [fixes], which are in time order. */
internal class RideCandidateFinder(
    private val track: VehicleTrack,
    private val fixes: List<PlayerFix>,
    private val log: RideLog,
) {
    private class Start(val stop: Int?, val fix: PlayerFix)

    private val isOfflineNow = log.offlinePeriods.any { it.endedAtEpochMillis == null }
    private val runs = track.sharedRuns(fixes)
    private val candidates = CandidateFactory(track)

    fun find(): List<RideCandidate> {
        val seen = runs.filter { it.movedTogether }.mapNotNull(::check)
        val covered = seen.filterIsInstance<RideCandidate.Accepted>().map { it.startMillis..it.endMillis }
        val underground = track.metroPassages(fixes)
            .filter { passage ->
                covered.none { passage.entry.atEpochMillis in it && passage.exit.atEpochMillis in it }
            }
            .map(candidates::underground)
        return seen + underground
    }

    /** True when this vehicle's next positions can still change the result. */
    fun isWorthFollowing(): Boolean {
        val lastRun = runs.lastOrNull()?.takeIf { it.movedTogether && it.separatedAt == null }
        val isPending = lastRun != null && isOfflineNow
        val isOnBoard = lastRun != null && isStillOnBoard(lastRun)
        val isUnderground = fixes.lastOrNull()?.let(track::mayCarryUnderground) == true
        return isPending || (!log.isFinished && (isOnBoard || isUnderground))
    }

    /** Null while there is nothing to tell the player yet. */
    private fun check(run: SharedRun): RideCandidate? = when {
        track.stops.isEmpty() ->
            candidates.rejected(run, RideRejectionReason.TRIP_UNKNOWN)
                .takeIf { log.isFinished || !isStillOnBoard(run) }
        run.sawSeparation -> checkSeenExit(run)
        isStillOnBoard(run) -> checkOnBoard(run)
        else -> checkUnseenExit(run)
    }

    private fun isStillOnBoard(run: SharedRun): Boolean {
        val isRecent = log.nowEpochMillis - run.last.atEpochMillis <= RideLimits.ONGOING_TIMEOUT_MILLIS
        return run.separatedAt == null &&
            !track.endedBefore(log.nowEpochMillis) &&
            (isRecent || run.last == fixes.last())
    }

    private fun checkSeenExit(run: SharedRun): RideCandidate? {
        val reached = track.reachedStopAt(run.last.atEpochMillis) ?: -1
        // Doors can open just before the stop, while the feed still counts the one before.
        val exit = listOf(reached, reached + 1)
            .filter { it in track.stops.indices && run.last.isNear(positionOf(it), RideLimits.EXIT_RADIUS_METERS) }
            .minByOrNull { run.last.position.distanceMetersTo(positionOf(it)) }
        val isTooEarlyToTell = !log.isFinished &&
            log.nowEpochMillis - run.last.atEpochMillis <= RideLimits.ON_FOOT_WINDOW_MILLIS + RideLimits.ON_FOOT_MILLIS
        return when {
            exit != null && leavesOnFoot(exit, run.last) ->
                accept(run, exit, run.last) ?: candidates.rejected(run, RideRejectionReason.NO_LATER_STOP)
            isTooEarlyToTell -> null
            else -> candidates.rejected(run, RideRejectionReason.NOT_LEFT_AT_STOP)
        }
    }

    private fun checkOnBoard(run: SharedRun): RideCandidate? {
        val lastMillis = run.last.atEpochMillis
        val reached = track.reachedStopAt(lastMillis) ?: -1
        return when {
            !log.isFinished -> accept(run, reached, run.last, RideStatus.ONGOING)
            isOfflineNow -> accept(run, reached, run.last, RideStatus.PENDING)
            // Tapping Finish at a stop counts as getting off there.
            track.isAtStopAt(lastMillis) ->
                accept(run, reached, run.last) ?: candidates.rejected(run, RideRejectionReason.NO_LATER_STOP)
            // Finish was tapped right after getting off, before the separation was certain.
            run.last != fixes.last() -> checkSeenExit(run)
            else -> candidates.rejected(run, RideRejectionReason.STILL_ON_BOARD)
        }
    }

    private fun checkUnseenExit(run: SharedRun): RideCandidate? {
        val reached = track.reachedStopAt(run.last.atEpochMillis) ?: -1
        val after = fixes.filter { it.atEpochMillis >= run.last.atEpochMillis }
        val exit = track.followStops(reached, after, isBackward = false)
        return when {
            isOfflineNow -> accept(run, exit.stop, exit.fix, RideStatus.PENDING)
            !exit.isContradicted && leavesOnFoot(exit.stop, exit.fix) ->
                accept(run, exit.stop, exit.fix) ?: candidates.rejected(run, RideRejectionReason.NO_LATER_STOP)
            else -> candidates.rejected(run, RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED)
        }
    }

    private fun startOf(run: SharedRun): Start {
        val seen = Start(track.firstStopBetween(run.first.atEpochMillis, run.last.atEpochMillis), run.first)
        val before = track.unseenBefore(run, fixes)
        val reached = track.reachedStopAt(run.first.atEpochMillis) ?: track.points.first().reachedStop
        if (before.isEmpty() || reached == null) return seen
        // Going back in time, the first stop to look for is the last one the vehicle had reached.
        val unseen = track.followStops(reached + 1, listOf(run.first) + before, isBackward = true)
        return if (unseen.stop <= reached) Start(unseen.stop, unseen.fix) else seen
    }

    private fun accept(
        run: SharedRun,
        exit: Int,
        end: PlayerFix,
        status: RideStatus = RideStatus.VERIFIED,
    ): RideCandidate.Accepted? {
        val start = startOf(run)
        // While the ride goes on, its boarding stop alone is worth showing.
        val firstPossibleExit = start.stop?.let { if (status == RideStatus.VERIFIED) it + 1 else it }
        return if (firstPossibleExit == null || exit < firstPossibleExit) {
            null
        } else {
            candidates.accepted(start.stop..exit, start.fix, end, status, track.averageDistance(run.fixes))
        }
    }

    private fun leavesOnFoot(stop: Int, fix: PlayerFix): Boolean =
        stop in track.stops.indices && fixes.showExitOnFoot(positionOf(stop), fix.atEpochMillis)

    private fun positionOf(stop: Int) = track.stops[stop].location.position
}

/** Builds the results for one vehicle. */
private class CandidateFactory(private val track: VehicleTrack) {
    fun accepted(
        range: IntRange,
        start: PlayerFix,
        end: PlayerFix,
        status: RideStatus,
        mismatch: Double,
    ) = RideCandidate.Accepted(
        ride = Ride(
            vehicle = track.vehicle,
            stops = range.map { index ->
                val reachedAt = track.reachedAtMillis(index) ?: end.atEpochMillis
                RideStop(track.stops[index], reachedAt.coerceIn(start.atEpochMillis, end.atEpochMillis))
            },
        ),
        status = status,
        startMillis = start.atEpochMillis,
        endMillis = end.atEpochMillis,
        mismatch = mismatch,
    )

    fun underground(passage: MetroPassage): RideCandidate {
        val arrival = track.reachedAtMillis(passage.stops.last) ?: passage.entry.atEpochMillis
        // Several trains can fit. The player most likely took the last one before coming out.
        val secondsToExit = (passage.exit.atEpochMillis - arrival) / 1_000.0
        return accepted(passage.stops, passage.entry, passage.exit, RideStatus.VERIFIED, secondsToExit)
    }

    fun rejected(run: SharedRun, reason: RideRejectionReason) = RideCandidate.Rejected(
        RejectedRide(track.vehicle, reason, run.first.atEpochMillis, run.last.atEpochMillis),
    )
}
