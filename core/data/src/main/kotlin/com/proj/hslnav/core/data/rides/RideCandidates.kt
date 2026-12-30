package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.PlayerFix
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
     * @property onwardNeed what has to be true for the exit to count, or null when it is proven.
     * @property mismatch lower is better, to choose between vehicles that count the same **Transit Locations**.
     * @property otherwise what the parts of a joined run give when its [onwardNeed] is not met.
     */
    data class Accepted(
        val ride: Ride,
        val status: RideStatus,
        override val window: LongRange,
        val onBoard: LongRange,
        val mismatch: Double,
        val onwardNeed: OnwardNeed? = null,
        val otherwise: List<RideCandidate> = emptyList(),
    ) : RideCandidate

    data class Rejected(val ride: RejectedRide) : RideCandidate {
        override val window = ride.startedAtEpochMillis..ride.endedAtEpochMillis
    }

    /** It is too early to tell. */
    data class Unsettled(override val window: LongRange) : RideCandidate
}

/** Joining runs never gives less than leaving them apart. */
private fun SharedRun.candidates(check: (SharedRun) -> RideCandidate): List<RideCandidate> {
    val whole = check(this)
    val apart = parts.filter(SharedRun::movedTogether).map(check)
    return when {
        apart.none { it is RideCandidate.Accepted } -> listOf(whole)
        whole is RideCandidate.Rejected -> apart
        whole is RideCandidate.Accepted -> listOf(whole.copy(otherwise = apart))
        else -> listOf(whole)
    }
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
    private val onBoardCheck = OnBoardCheck(track, fixes, log)

    fun find(): List<RideCandidate> {
        val seen = runs.filter { it.movedTogether }.flatMap { it.candidates(::check) }
        val covered = seen.filterIsInstance<RideCandidate.Accepted>().map { it.window }
        val underground = track.metroPassages(fixes)
            .filter { passage ->
                covered.none { passage.entry.atEpochMillis in it && passage.exit.atEpochMillis in it }
            }
            .map(candidates::underground)
        // Joggers pass the vehicle's stops too, but they do not stand there.
        val tooSlowToTell = runs
            .filter { it.mayHaveMovedTogether && (log.isFinished || it.separatedAt != null) }
            .filter { track.stoodAtTwoStops(it, fixes) }
            .map { candidates.rejected(it, RideRejectionReason.NOT_CLEARLY_ON_BOARD) }
        return seen + underground + tooSlowToTell
    }

    /** True when this vehicle's next positions can still change the result. */
    fun isWorthFollowing(): Boolean {
        val lastRun = runs.lastOrNull()?.takeIf { it.movedTogether && it.separatedAt == null }
        val isPending = lastRun != null && onBoardCheck.isWaitingToBeOnline(lastRun)
        val isOnBoard = lastRun != null && onBoardCheck.isStillOnBoard(lastRun)
        val isUnderground = fixes.lastOrNull()?.let(track::mayCarryUnderground) == true
        val mayBeOnTrain = track.mayStillCarryAfter(runs, fixes, log.nowEpochMillis)
        return isPending || (!log.isFinished && (isOnBoard || isUnderground || mayBeOnTrain))
    }

    /** True when the player left the place in [need] with this vehicle, even if that **Ride** does not count. */
    fun tookPlayerOn(need: OnwardNeed, after: Ride): Boolean =
        after.vehicle != track.vehicle && track.tookPlayerOn(need, runs, fixes)

    private fun check(run: SharedRun): RideCandidate {
        val isOnBoard = !log.isFinished && onBoardCheck.isStillOnBoard(run)
        val lostAround = track.lostAroundExit(run, fixes)
        return when {
            track.stops.isEmpty() && isOnBoard -> candidates.unsettled(run, log)
            track.stops.isEmpty() -> candidates.rejected(run, RideRejectionReason.TRIP_UNKNOWN)
            lostAround != null -> checkExitDuringGap(run, lostAround.first, lostAround.second)
            run.sawSeparation -> checkSeenExit(run)
            isOnBoard -> accept(run, onBoardCheck.unseenEndOf(run).stop, RideStatus.ONGOING)
                ?: candidates.unsettled(run, log)
            run.last == fixes.last() -> checkLastFix(run)
            else -> checkUnseenExit(run)
        }
    }

    private fun checkSeenExit(run: SharedRun): RideCandidate {
        val exit = track.exitStopNear(run)
        val proof = exit?.let { exitCheck.whenSeen(run, it) } ?: ExitProof.NONE
        return when {
            exit != null && proof != ExitProof.NONE -> acceptExit(run, exit, proof, seenAgain = run.last)
            onBoardCheck.isTooEarlyToTell(run.last) -> settling(run)
            else -> candidates.rejected(run, RideRejectionReason.NOT_LEFT_AT_STOP)
        }
    }

    private fun checkExitDuringGap(run: SharedRun, last: PlayerFix, next: PlayerFix): RideCandidate {
        val exit = track.exitDuringGap(last, next, isOnFoot = exitCheck.continuesOnFoot(next))
        return when {
            onBoardCheck.isTooEarlyToTell(next) -> settling(run)
            exit != null -> acceptExit(run, exit.stop, exitCheck.afterGap(last, exit, next), seenAgain = next)
            else -> candidates.rejected(run, RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED)
        }
    }

    /** The **Ride** stays visible until its exit is certain. */
    private fun settling(run: SharedRun): RideCandidate =
        accept(run, track.stopReachedBy(run), RideStatus.ONGOING) ?: candidates.unsettled(run, log)

    /** The **Ongoing Journey** ended, or the signal was lost for good, next to the vehicle. */
    private fun checkLastFix(run: SharedRun): RideCandidate {
        val confirmed = track.confirmedStop(run)
        return when {
            onBoardCheck.isWaitingToBeOnline(run) ->
                accept(run, track.stopReachedBy(run), RideStatus.PENDING) ?: candidates.unsettled(run, log)
            // Tapping Finish at a stop counts as getting off there.
            confirmed != null -> accept(run, confirmed) ?: candidates.noLaterStop(run)
            else -> candidates.rejected(run, RideRejectionReason.STILL_ON_BOARD)
        }
    }

    private fun checkUnseenExit(run: SharedRun): RideCandidate {
        val part = onBoardCheck.unseenEndOf(run)
        val confirmed = track.confirmedStop(run)
            ?.takeIf { exitCheck.isLastBeforeGap(run.last) && (part.visits.isEmpty() || part.stop == it) }
        return when {
            onBoardCheck.isWaitingToBeOnline(run) ->
                accept(run, part.stop, RideStatus.PENDING, part) ?: candidates.unsettled(run, log)
            part.isContradicted -> candidates.rejected(run, RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED)
            confirmed != null -> accept(run, confirmed) ?: candidates.noLaterStop(run)
            exitCheck.whenUnseen(part.stop, part.fix) == ExitProof.PROVEN ->
                accept(run, part.stop, unseenEnd = part) ?: candidates.noLaterStop(run)
            else -> candidates.rejected(run, RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED)
        }
    }

    /** @param seenAgain the first fix that can belong to the next vehicle. */
    private fun acceptExit(run: SharedRun, exit: Int, proof: ExitProof, seenAgain: PlayerFix): RideCandidate {
        val place = track.stops[exit].location.position
        val lastThere = track.lastFixAt(place, run) ?: run.last
        val need = OnwardNeed(
            place = place,
            window = lastThere.atEpochMillis..seenAgain.atEpochMillis + RideLimits.ON_FOOT_WINDOW_MILLIS,
            isTooEarlyToTell = onBoardCheck.isTooEarlyToTell(seenAgain),
        )
        return accept(run, exit)?.copy(onwardNeed = need.takeIf { proof == ExitProof.NEEDS_ONWARD_RIDE })
            ?: candidates.noLaterStop(run)
    }

    private fun accept(
        run: SharedRun,
        exit: Int,
        status: RideStatus = RideStatus.VERIFIED,
        unseenEnd: UnseenPart? = null,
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
        ).copy(mismatch = track.averageDistance(run.fixes))
    }
}
