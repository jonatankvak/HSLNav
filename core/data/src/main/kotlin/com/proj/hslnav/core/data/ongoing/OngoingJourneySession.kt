package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.RideStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Holds the **Ongoing Journey** and its saved copy. Everything that reads or changes the log goes
 * through [edit], so changes from the screen, the location stream and the feed never overlap.
 */
@Singleton
internal class OngoingJourneySession @Inject constructor(
    private val saver: OngoingJourneySaver,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {
    private val _state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Loading)

    /**
     * Triggers a one-time load from the **Durable Store** on first collection while still exposing
     * synchronous state updates from [begin] and [edit] via [StateFlow.value].
     */
    val state: StateFlow<OngoingJourneyState> = _state.asStateFlow()

    val phase: OngoingJourneyPhase? get() = _state.value.journeyOrNull?.phase

    private val lock = Mutex()
    private var log: OngoingJourneyLog? = null
    private var latestMatches: MatchedSnapshot? = null

    init {
        applicationScope.launch {
            _state.subscriptionCount.first { it > 0 }
            if (_state.value == OngoingJourneyState.Loading) ensureLoaded()
        }
    }

    /** Reads the saved journey once if it has not been loaded yet. */
    suspend fun ensureLoaded() = onceLoaded { }

    private suspend fun loadSaved() {
        val saved = saver.load()
        log = saved?.log
        latestMatches = null
        _state.value = saved?.let { OngoingJourneyState.Active(it.toOngoingJourney()) } ?: OngoingJourneyState.None
    }

    /**
     * Fails when it cannot be saved, because then it would be lost with the app.
     * Returns true when a new journey began.
     */
    suspend fun begin(new: OngoingJourneyLog): Boolean = onceLoaded {
        if (phase != null && phase != OngoingJourneyPhase.ENDED) return@onceLoaded false
        saver.create(new)
        log = new
        latestMatches = null
        _state.value = OngoingJourneyState.Active(LoadedOngoingJourney(new, outcome = null).toOngoingJourney())
        true
    }

    /** Runs [block] with the current log, or returns null when there is no **Ongoing Journey**. */
    suspend fun <T> edit(block: suspend Editor.(OngoingJourneyLog) -> T): T? = onceLoaded {
        log?.let { Editor(it).block(it) }
    }

    suspend fun onVehicles(
        vehicles: LiveVehicles,
        monitor: FeedMonitor,
        clock: DeviceClock,
    ) = edit { current ->
        saver.add(current.addSightings(vehicles.vehicles, clock.nowMillis()))
        monitor.onConnection(vehicles.isConnected, clock.nowMillis())
        update { journey ->
            journey.copy(currentVehicle = journey.currentVehicle?.let { current.lastSighting(it.id) })
        }
    }

    suspend fun saveSteps(
        monitor: FeedMonitor,
        awaited: Set<LiveVehicleId>,
        clock: DeviceClock,
        diagnostics: Diagnostics,
    ) = edit { current ->
        saver.flush(current.id)
        monitor.update(awaited, clock.nowMillis())
        saver.saveOfflinePeriods(current)
        showConnection(current.isOffline && !monitor.isConnected, diagnostics)
    }

    /**
     * Loads the saved journey if that has not happened yet, then runs [block].
     *
     * Leaving the screen must not stop a change halfway or while it waits for its turn. The work grows
     * with the length of the journey, so it never runs on the caller's thread.
     */
    private suspend fun <T> onceLoaded(block: suspend () -> T): T = withContext(NonCancellable + dispatcher) {
        lock.withLock {
            if (_state.value == OngoingJourneyState.Loading) loadSaved()
            block()
        }
    }

    inner class Editor(private val current: OngoingJourneyLog) {
        val saver: OngoingJourneySaver get() = this@OngoingJourneySession.saver

        fun currentMatches(): MatchedSnapshot? = latestMatches?.takeIf { it.isCurrentFor(current) }

        fun update(change: (OngoingJourney) -> OngoingJourney) {
            val journey = _state.value.journeyOrNull ?: return
            _state.value = OngoingJourneyState.Active(change(journey))
        }

        fun publish(snapshot: MatchedSnapshot) {
            if (!snapshot.isCurrentFor(current)) return
            latestMatches = snapshot
            val answered = snapshot.matches.withAnswers(current.answers)
            update {
                it.withRides(answered).copy(
                    questions = answered.rides.questions(),
                    path = current.toPath(answered.rides),
                )
            }
        }

        /** The vehicle always belongs to the rides, so that an answer shows at once. */
        fun OngoingJourney.withRides(answered: RideMatches): OngoingJourney {
            val vehicle = answered.rides.lastOrNull { it.status == RideStatus.ONGOING }?.options?.first()?.vehicle
            return copy(
                rides = answered.rides,
                rejected = answered.rejected,
                currentVehicle = vehicle?.let { current.lastSighting(it.id) },
            )
        }

        /** Also logs connection changes, but only when the state changed. */
        fun showConnection(isOffline: Boolean, diagnostics: Diagnostics) = update {
            if (it.isOffline != isOffline) diagnostics.log(DiagnosticEvent.JourneyConnection(it.id, isOffline))
            it.copy(isOffline = isOffline)
        }

        /** Returns false when tracking was already over, for example after a second tap on Finish. */
        suspend fun finishTracking(atMillis: Long): Boolean {
            if (phase != OngoingJourneyPhase.TRACKING) return false
            current.finish(atMillis)
            latestMatches = null
            saver.flush(current.id)
            saver.saveInfo(current, outcome = null)
            update {
                it.copy(
                    phase = OngoingJourneyPhase.VERIFYING,
                    finishedAtEpochMillis = atMillis,
                    currentVehicle = null,
                    path = current.toPath(it.rides),
                )
            }
            return true
        }

        suspend fun end(outcome: OngoingJourneyOutcome) {
            latestMatches = null
            saver.saveInfo(current, outcome)
            update {
                it.copy(
                    phase = OngoingJourneyPhase.ENDED,
                    rejected = outcome.rejected,
                    questions = emptyList(),
                    acceptedJourneyId = outcome.acceptedJourneyId,
                )
            }
        }

        suspend fun delete() {
            saver.delete(current.id)
            log = null
            latestMatches = null
            _state.value = OngoingJourneyState.None
        }
    }
}

/** Matches tied to the journey identity and finish status they were computed from. */
internal data class MatchedSnapshot(
    val journeyId: String,
    val isFinished: Boolean,
    val matches: RideMatches,
) {
    fun isCurrentFor(log: OngoingJourneyLog): Boolean =
        log.id == journeyId && (log.finishedAtEpochMillis != null) == isFinished
}

private fun LoadedOngoingJourney.toOngoingJourney() = OngoingJourney(
    id = log.id,
    startedAtEpochMillis = log.startedAtEpochMillis,
    finishedAtEpochMillis = log.finishedAtEpochMillis,
    phase = when {
        outcome != null -> OngoingJourneyPhase.ENDED
        log.finishedAtEpochMillis != null -> OngoingJourneyPhase.VERIFYING
        else -> OngoingJourneyPhase.TRACKING
    },
    path = log.toPath(rides = emptyList()),
    rejected = outcome?.rejected.orEmpty(),
    acceptedJourneyId = outcome?.acceptedJourneyId,
)
