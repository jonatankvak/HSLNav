package com.proj.hslnav.core.data.ongoing

import android.util.Log
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.data.rides.RideMatcher
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RideRejectionReason
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Trip details can still be missing for a vehicle the player only just left. */
private const val MISSING_TRIP_MILLIS = 2 * 60_000L

/** Matches what is recorded of the **Ongoing Journey**, and logs how that went. */
internal class OngoingJourneyMatcher(
    private val journal: OngoingJourneyJournal,
    private val diagnostics: Diagnostics,
    private val dispatcher: CoroutineDispatcher,
) {
    private val matcher = RideMatcher()
    private val lastOutcome = AtomicReference<DiagnosticEvent.RidesMatched?>(null)
    private val hasReportedFailure = AtomicBoolean(false)

    /**
     * Matching takes longer the longer the journey is, so new data can still arrive meanwhile.
     * Returns null when there is nothing to match or matching failed.
     */
    suspend fun match(): MatchedSnapshot? {
        val (journeyId, phase, rideLog) = journal.recorded() ?: return null
        return withContext(dispatcher) {
            val startedAt = System.nanoTime()
            try {
                val matches = matcher.match(rideLog)
                val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                logOutcome(matches.toDiagnosticEvent(journeyId, phase.stableName, rideLog, elapsedMs))
                MatchedSnapshot(journeyId, rideLog.isFinished, rideLog.isOfflineNow, matches)
            } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
                // A bug in matching must not stop the recording. The log can be matched again later.
                Log.e("OngoingJourney", "Matching failed", failure)
                // The same log usually fails again every few seconds.
                if (!hasReportedFailure.getAndSet(true)) diagnostics.report(failure)
                null
            }
        }
    }

    private fun logOutcome(outcome: DiagnosticEvent.RidesMatched) {
        if (!outcome.hasSameOutcomeAs(lastOutcome.getAndSet(outcome))) diagnostics.log(outcome)
    }
}

/** Null when seeing vehicles again cannot change the result of a finished journey. */
internal fun MatchedSnapshot.vehiclesToLookFor(nowMillis: Long): Set<LiveVehicleId>? {
    val withoutTrip = matches.rejected.filter {
        it.reason == RideRejectionReason.TRIP_UNKNOWN && nowMillis - it.endedAtEpochMillis <= MISSING_TRIP_MILLIS
    }
    return (matches.vehiclesToFollow + withoutTrip.mapNotNull { it.vehicle?.id })
        .takeIf { hasPendingRide || withoutTrip.isNotEmpty() || isOffline }
}

/** Says how matching went, but not which vehicles, routes or stops were involved. */
internal fun RideMatches.toDiagnosticEvent(journeyId: String, phase: String, log: RideLog, durationMillis: Long) =
    DiagnosticEvent.RidesMatched(
        journeyId = journeyId,
        phase = phase,
        rides = rides.map { it.status.name },
        modes = rides.mapNotNull { it.options.first().vehicle?.mode?.name },
        undecidedCount = rides.count(MatchedRide::needsAnswer),
        rejected = rejected.map { it.reason.name },
        locationCount = log.fixes.size,
        vehiclePositionCount = log.vehicleSightings.size,
        durationMillis = durationMillis,
    )
