package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus

/** What one vehicle's track says about a stretch of the player's travel. */
internal sealed interface RideCandidate {
    /** From the first to the last fix the candidate explains. */
    val window: LongRange

    /**
     * @property onBoard from leaving the **Boarding Stop** to reaching the **Exit Stop**. The
     * player can only be on board one vehicle at a time, but can stand beside several.
     * @property mismatch lower is better, to choose between vehicles that count the same **Stops**.
     */
    data class Accepted(
        val ride: Ride,
        val status: RideStatus,
        override val window: LongRange,
        val onBoard: LongRange,
        val mismatch: Double,
        val needsOnwardRide: Boolean = false,
    ) : RideCandidate

    data class Rejected(val ride: RejectedRide) : RideCandidate {
        override val window = ride.startedAtEpochMillis..ride.endedAtEpochMillis
    }

    /** It is too early to tell. */
    data class Unsettled(override val window: LongRange) : RideCandidate
}

/** Checks one vehicle's track against the player's usable [fixes], which are in time order. */
internal class RideCandidateFinder(
    private val track: VehicleTrack,
    private val fixes: List<PlayerFix>,
    private val log: RideLog,
) {
    private val runs = track.sharedRuns(fixes)
    private val candidates = CandidateFactory(track)
    private val exitCheck = ExitCheck(track, fixes)

    fun find(): List<RideCandidate> {
        val seen = runs.filter { it.movedTogether }.map(::check)
        val covered = seen.filterIsInstance<RideCandidate.Accepted>().map { it.window }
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
        val isPending = lastRun != null && log.isOfflineNow
        val isOnBoard = lastRun != null && isStillOnBoard(lastRun)
        val isUnderground = fixes.lastOrNull()?.let(track::mayCarryUnderground) == true
        return isPending || (!log.isFinished && (isOnBoard || isUnderground))
    }

    private fun check(run: SharedRun): RideCandidate {
        val isOnBoard = !log.isFinished && isStillOnBoard(run)
        return when {
            track.stops.isEmpty() ->
                if (isOnBoard) unsettled(run) else candidates.rejected(run, RideRejectionReason.TRIP_UNKNOWN)
            run.sawSeparation -> checkSeenExit(run)
            isOnBoard -> accept(run, track.stopReachedBy(run), RideStatus.ONGOING) ?: unsettled(run)
            run.last == fixes.last() -> checkLastFix(run)
            else -> checkUnseenExit(run)
        }
    }

    private fun isStillOnBoard(run: SharedRun): Boolean {
        val isRecent = log.nowEpochMillis - run.last.atEpochMillis <= RideLimits.ONGOING_TIMEOUT_MILLIS
        return run.separatedAt == null &&
            !track.endedBefore(log.nowEpochMillis) &&
            (isRecent || run.last == fixes.last())
    }

    private fun checkSeenExit(run: SharedRun): RideCandidate {
        val exit = track.exitStopNear(run)
        val proof = exit?.let { exitCheck.whenSeen(run, it) } ?: ExitProof.NONE
        val isTooEarlyToTell = !log.isFinished &&
            log.nowEpochMillis - run.last.atEpochMillis <= RideLimits.ON_FOOT_WINDOW_MILLIS + RideLimits.ON_FOOT_MILLIS
        return when {
            exit != null && proof != ExitProof.NONE ->
                accept(run, exit, needsOnwardRide = proof == ExitProof.NEEDS_ONWARD_RIDE) ?: noLaterStop(run)
            isTooEarlyToTell -> unsettled(run)
            else -> candidates.rejected(run, RideRejectionReason.NOT_LEFT_AT_STOP)
        }
    }

    /** The **Ongoing Journey** ended, or the signal was lost for good, next to the vehicle. */
    private fun checkLastFix(run: SharedRun): RideCandidate {
        val confirmed = track.confirmedStop(run)
        return when {
            log.isOfflineNow -> accept(run, track.stopReachedBy(run), RideStatus.PENDING) ?: unsettled(run)
            // Tapping Finish at a stop counts as getting off there.
            confirmed != null -> accept(run, confirmed) ?: noLaterStop(run)
            else -> candidates.rejected(run, RideRejectionReason.STILL_ON_BOARD)
        }
    }

    private fun checkUnseenExit(run: SharedRun): RideCandidate {
        val after = fixes.filter { it.atEpochMillis >= run.last.atEpochMillis }
        val part = track.followStops(track.stopReachedBy(run), after, isBackward = false)
        val confirmed = track.confirmedStop(run)
            ?.takeIf { exitCheck.isLastBeforeGap(run.last) && (part.visits.isEmpty() || part.stop == it) }
        return when {
            log.isOfflineNow -> accept(run, part.stop, RideStatus.PENDING, part) ?: unsettled(run)
            part.isContradicted -> candidates.rejected(run, RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED)
            confirmed != null -> accept(run, confirmed) ?: noLaterStop(run)
            exitCheck.whenUnseen(part.stop, part.fix) == ExitProof.PROVEN ->
                accept(run, part.stop, unseenEnd = part) ?: noLaterStop(run)
            else -> candidates.rejected(run, RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED)
        }
    }

    private fun accept(
        run: SharedRun,
        exit: Int,
        status: RideStatus = RideStatus.VERIFIED,
        unseenEnd: UnseenPart? = null,
        needsOnwardRide: Boolean = false,
    ): RideCandidate.Accepted? {
        val unseenStart = track.unseenStartOf(run, fixes)
        val boarding = unseenStart?.stop ?: track.firstStopBetween(run.first.atEpochMillis, run.last.atEpochMillis)
        // While the ride goes on, its boarding stop alone is worth showing.
        val firstPossibleExit = boarding?.let { if (status == RideStatus.VERIFIED) it + 1 else it }
        if (firstPossibleExit == null || exit < firstPossibleExit) return null
        return candidates.accepted(
            range = boarding..exit,
            start = unseenStart?.fix ?: run.first,
            end = unseenEnd?.fix ?: run.last,
            status = status,
            visits = unseenStart?.visits.orEmpty() + unseenEnd?.visits.orEmpty(),
        ).copy(mismatch = track.averageDistance(run.fixes), needsOnwardRide = needsOnwardRide)
    }

    private fun noLaterStop(run: SharedRun) = candidates.rejected(run, RideRejectionReason.NO_LATER_STOP)

    private fun unsettled(run: SharedRun) =
        RideCandidate.Unsettled(run.first.atEpochMillis..maxOf(run.last.atEpochMillis, log.nowEpochMillis))
}
