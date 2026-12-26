package com.proj.hslnav.core.data.ongoing

import android.util.Log
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.rides.RideMatcher
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** **Pending Rides** hold back the reveal for at most this long. */
internal const val MAX_HOLD_MILLIS = 24 * 60 * 60_000L

/** How long to wait for the feed when a finished journey needs it. */
internal const val CONNECT_WAIT_MILLIS = 45_000L
private const val CHECK_FEED_MILLIS = 1_000L

/** Trip details can still be missing for a vehicle the player only just left. */
private const val MISSING_TRIP_MILLIS = 2 * 60_000L

/** Turns a finished **Ongoing Journey** into a **Journey** made of its **Verified Rides**. */
internal class OngoingJourneyVerifier internal constructor(
    private val session: OngoingJourneySession,
    private val journeys: JourneyRepository,
    private val liveVehicles: LiveVehicleRepository,
    private val clock: OngoingJourneyClock,
    private val dispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        session: OngoingJourneySession,
        journeys: JourneyRepository,
        liveVehicles: LiveVehicleRepository,
        clock: OngoingJourneyClock,
    ) : this(session, journeys, liveVehicles, clock, Dispatchers.Default)

    // The location layer already drops fake locations where they are not allowed.
    private val matcher = RideMatcher(acceptsFakeLocations = false)

    /**
     * Matching takes longer the longer the journey is, so new data can still arrive meanwhile.
     * Returns null when there is nothing to match or matching failed.
     */
    suspend fun match(): RideMatches? {
        val rideLog = session.edit { log -> log.toRideLog(clock.nowMillis()) } ?: return null
        return withContext(dispatcher) {
            try {
                matcher.match(rideLog)
            } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
                // A bug in matching must not stop the recording. The log can be matched again later.
                Log.e("OngoingJourney", "Matching failed", failure)
                null
            }
        }
    }

    /** Leaves the phase at [OngoingJourneyPhase.VERIFYING] while a **Pending Ride** needs the internet. */
    suspend fun verify() {
        val wanted = match()?.let { vehiclesToLookFor(it) }
        if (wanted != null) lookAgain(wanted)
        val matches = match()
        if (matches == null) {
            // Matching fails for this log every time, and it must not block the next journey forever.
            if (isHoldOver()) session.edit { end(OngoingJourneyOutcome(null, emptyList())) }
            return
        }
        session.edit { publish(matches) }
        val isPending = matches.rides.any { it.status == RideStatus.PENDING }
        if (!isPending || isHoldOver()) acceptRides(matches)
    }

    /** Asks the player first when the answer still changes which **Stops** count. */
    suspend fun acceptRides() {
        match()?.let { acceptRides(it) }
    }

    private suspend fun acceptRides(matches: RideMatches) = session.edit { log ->
        if (session.phase == OngoingJourneyPhase.ENDED) return@edit
        val rides = matches.rides.withAnswers(log.answers)
        val questions = rides.filter { it.status == RideStatus.VERIFIED }.questions()
        if (questions.isNotEmpty() && !isHoldOver(log)) {
            update { it.copy(phase = OngoingJourneyPhase.ASKING, questions = questions) }
            return@edit
        }
        val journey = log.toAcceptedJourney(rides, clock.nowMillis())
        // Already there when the app was closed between saving it and saving the outcome.
        val isSaved = journey == null ||
            journeys.getJourneyById(journey.id) != null ||
            journeys.saveAcceptedJourney(journey).isSuccess
        val unconfirmed = rides.filter { it.status == RideStatus.PENDING }.map(MatchedRide::asUnconfirmed)
        if (isSaved) end(OngoingJourneyOutcome(journey?.id, matches.rejected + unconfirmed))
    }

    private suspend fun isHoldOver(): Boolean = session.edit { log -> isHoldOver(log) } == true

    private fun isHoldOver(log: OngoingJourneyLog): Boolean =
        clock.nowMillis() - (log.finishedAtEpochMillis ?: clock.nowMillis()) >= MAX_HOLD_MILLIS

    /** Null when seeing vehicles again cannot change the result. */
    private suspend fun vehiclesToLookFor(matches: RideMatches): Set<LiveVehicleId>? = session.edit { log ->
        val withoutTrip = matches.rejected.filter {
            it.reason == RideRejectionReason.TRIP_UNKNOWN &&
                clock.nowMillis() - it.endedAtEpochMillis <= MISSING_TRIP_MILLIS
        }
        val isPending = matches.rides.any { it.status == RideStatus.PENDING }
        (matches.vehiclesToFollow + withoutTrip.mapNotNull { it.vehicle?.id })
            .takeIf { isPending || withoutTrip.isNotEmpty() || log.isOffline }
    }

    /** Where the vehicles are now shows whether the unseen part of a **Pending Ride** is right. */
    private suspend fun lookAgain(wanted: Set<LiveVehicleId>) = coroutineScope {
        val monitor = session.edit { log -> FeedMonitor(log, clock.nowMillis()) }
        val position = session.edit { log -> log.lastFix?.position }
        if (monitor == null || position == null) return@coroutineScope
        launch {
            liveVehicles.observeNearbyVehicles(flowOf(position), flowOf(wanted))
                .collect { session.onVehicles(it, monitor, clock) }
        }
        val giveUpAt = clock.nowMillis() + CONNECT_WAIT_MILLIS
        while (true) {
            val keepWaiting = session.edit {
                !monitor.hasLookedAgain(wanted, clock.nowMillis()) &&
                    (monitor.isConnected || clock.nowMillis() < giveUpAt)
            } == true
            if (!keepWaiting) break
            delay(CHECK_FEED_MILLIS)
        }
        session.edit { log ->
            saver.flush(log.id)
            if (log.isOffline) {
                monitor.update(wanted, clock.nowMillis())
                saver.saveOfflinePeriods(log)
                update { it.copy(isOffline = log.isOffline && !monitor.isConnected) }
            }
        }
        coroutineContext.cancelChildren()
    }
}

/** The 24 hours are over and its offline parts were never checked. */
private fun MatchedRide.asUnconfirmed() = options.first().let { ride ->
    RejectedRide(
        vehicle = ride.vehicle,
        reason = RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED,
        startedAtEpochMillis = ride.boardingStop.visitedAtEpochMillis,
        endedAtEpochMillis = ride.exitStop.visitedAtEpochMillis,
    )
}
