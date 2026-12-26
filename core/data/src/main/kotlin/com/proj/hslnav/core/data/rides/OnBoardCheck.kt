package com.proj.hslnav.core.data.rides

/** Decides whether a **Ride** can still be going on, or needs more time before it is settled. */
internal class OnBoardCheck(
    private val track: VehicleTrack,
    private val fixes: List<PlayerFix>,
    private val log: RideLog,
) {
    fun isStillOnBoard(run: SharedRun): Boolean {
        val isRecent = log.nowEpochMillis - run.last.atEpochMillis <= RideLimits.ONGOING_TIMEOUT_MILLIS
        val canBeOnBoard = run.separatedAt == null && !track.endedBefore(log.nowEpochMillis)
        return canBeOnBoard && (isRecent || run.last == fixes.last() || keepsTravelingUnseen(run))
    }

    /** The vehicle stopped reporting, but the player still moves along its way. */
    private fun keepsTravelingUnseen(run: SharedRun): Boolean {
        val part = unseenEndOf(run)
        val reachedStopLately = log.nowEpochMillis - part.fix.atEpochMillis <= RideLimits.UNSEEN_ONGOING_MILLIS
        val latest = fixes.filter { log.nowEpochMillis - it.atEpochMillis <= RideLimits.ONGOING_TIMEOUT_MILLIS }
        return !isWaitingToBeOnline(run) && !part.isContradicted && (reachedStopLately || latest.reachRideSpeed())
    }

    /** Being offline later says nothing about a **Ride** that had already ended. */
    fun isWaitingToBeOnline(run: SharedRun): Boolean = log.offlinePeriods.any {
        it.endedAtEpochMillis == null &&
            it.startedAtEpochMillis - run.last.atEpochMillis <= RideLimits.ONGOING_TIMEOUT_MILLIS
    }

    fun unseenEndOf(run: SharedRun): UnseenPart {
        val after = fixes.filter { it.atEpochMillis >= run.last.atEpochMillis }
        return track.followStops(track.stopReachedBy(run), after, isBackward = false)
    }

    fun isTooEarlyToTell(fix: PlayerFix): Boolean = !log.isFinished &&
        log.nowEpochMillis - fix.atEpochMillis <= RideLimits.ON_FOOT_WINDOW_MILLIS + RideLimits.ON_FOOT_MILLIS
}
