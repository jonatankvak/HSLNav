package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.data.ongoing.withQuestions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Changes phase only where the real repository does. The counts include calls that change nothing,
 * so a test can check that a call was passed on without setting up a journey first.
 */
class FakeOngoingJourneyRepository(
    initialState: OngoingJourneyState = OngoingJourneyState.None,
) : OngoingJourneyRepository {
    private val mutableState = MutableStateFlow(initialState)
    override val state: StateFlow<OngoingJourneyState> = mutableState.asStateFlow()

    var startResult: Result<Unit> = Result.success(Unit)
    var startCount: Int = 0
        private set
    var finishCount: Int = 0
        private set
    var dismissCount: Int = 0
        private set
    var runCount: Int = 0
        private set
    var verifyCount: Int = 0
        private set
    val recordedAnswers: MutableList<Pair<Long, VehicleChoice>> = mutableListOf()

    fun setState(nextState: OngoingJourneyState) {
        mutableState.value = nextState
    }

    override suspend fun start(): Result<Unit> {
        startCount += 1
        val phase = mutableState.value.journeyOrNull?.phase
        if (startResult.isSuccess && (phase == null || phase is OngoingJourneyPhase.Ended)) {
            mutableState.value = OngoingJourneyState.Active(
                OngoingJourney(
                    id = "fake-ongoing-$startCount",
                    startedAtEpochMillis = 1_000L,
                    phase = OngoingJourneyPhase.Tracking(),
                ),
            )
        }
        return startResult
    }

    override suspend fun finish() {
        finishCount += 1
        val current = mutableState.value.journeyOrNull ?: return
        val tracking = current.phase as? OngoingJourneyPhase.Tracking ?: return
        mutableState.value = OngoingJourneyState.Active(
            current.copy(
                phase = OngoingJourneyPhase.Verifying(
                    finishedAtEpochMillis = current.startedAtEpochMillis + 60_000L,
                    questions = tracking.questions,
                ),
            ),
        )
    }

    override suspend fun answer(rideStartedAtEpochMillis: Long, choice: VehicleChoice) {
        recordedAnswers += rideStartedAtEpochMillis to choice
        val current = mutableState.value.journeyOrNull ?: return
        val answered = current.questions
            .lastOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }
            ?: return
        mutableState.value = OngoingJourneyState.Active(
            current.copy(phase = current.phase.withQuestions(current.questions - answered)),
        )
    }

    override suspend fun dismiss() {
        dismissCount += 1
        if (mutableState.value.journeyOrNull?.phase is OngoingJourneyPhase.Ended) {
            mutableState.value = OngoingJourneyState.None
        }
    }

    override suspend fun run() {
        runCount += 1
    }

    override suspend fun verify() {
        verifyCount += 1
    }
}
