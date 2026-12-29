package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.RideStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
) {
    private val _state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Loading)
    val state: StateFlow<OngoingJourneyState> = _state.asStateFlow()
    val phase: OngoingJourneyPhase? get() = _state.value.journeyOrNull?.phase

    private val lock = Mutex()
    private var log: OngoingJourneyLog? = null

    /**
     * Reads the saved journey after an app start, so that [state] is no longer Loading. Only needed
     * before reading [state]: [begin] and [edit] load the saved journey themselves.
     */
    suspend fun load() = onceLoaded { }

    private suspend fun loadSaved() {
        val saved = saver.load()
        log = saved?.log
        _state.value = saved?.let { OngoingJourneyState.Active(it.toOngoingJourney()) } ?: OngoingJourneyState.None
    }

    /** Fails when it cannot be saved, because then it would be lost with the app. */
    suspend fun begin(new: OngoingJourneyLog) = onceLoaded {
        if (phase != null && phase != OngoingJourneyPhase.ENDED) return@onceLoaded
        saver.create(new)
        log = new
        _state.value = OngoingJourneyState.Active(SavedOngoingJourney(new, outcome = null).toOngoingJourney())
    }

    /** Runs [block] with the current log, or returns null when there is no **Ongoing Journey**. */
    suspend fun <T> edit(block: suspend Editor.(OngoingJourneyLog) -> T): T? = onceLoaded {
        log?.let { Editor(it).block(it) }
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

        fun update(change: (OngoingJourney) -> OngoingJourney) {
            val journey = _state.value.journeyOrNull ?: return
            _state.value = OngoingJourneyState.Active(change(journey))
        }

        fun publish(matches: RideMatches) {
            val answered = matches.withAnswers(current.answers)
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

        suspend fun finishTracking(atMillis: Long) {
            if (phase != OngoingJourneyPhase.TRACKING) return
            current.finish(atMillis)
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
        }

        suspend fun end(outcome: OngoingJourneyOutcome) {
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
            _state.value = OngoingJourneyState.None
        }
    }
}

private fun SavedOngoingJourney.toOngoingJourney() = OngoingJourney(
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
