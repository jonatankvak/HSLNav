package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.model.LiveVehicleId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    val recordedAnswers: MutableList<Pair<Long, List<LiveVehicleId>>> = mutableListOf()

    fun setState(nextState: OngoingJourneyState) {
        mutableState.value = nextState
    }

    override suspend fun start(): Result<Unit> {
        startCount += 1
        if (startResult.isSuccess && mutableState.value !is OngoingJourneyState.Active) {
            mutableState.value = OngoingJourneyState.Active(
                OngoingJourney(
                    id = "fake-ongoing-$startCount",
                    startedAtEpochMillis = 1_000L,
                    finishedAtEpochMillis = null,
                    phase = OngoingJourneyPhase.TRACKING,
                ),
            )
        }
        return startResult
    }

    override suspend fun finish() {
        finishCount += 1
        val current = (mutableState.value as? OngoingJourneyState.Active)?.journey ?: return
        mutableState.value = OngoingJourneyState.Active(
            current.copy(
                phase = OngoingJourneyPhase.VERIFYING,
                finishedAtEpochMillis = current.startedAtEpochMillis + 60_000L,
            ),
        )
    }

    override suspend fun answer(rideStartedAtEpochMillis: Long, vehicleIds: List<LiveVehicleId>) {
        recordedAnswers += rideStartedAtEpochMillis to vehicleIds
        val current = (mutableState.value as? OngoingJourneyState.Active)?.journey ?: return
        val answered = current.questions
            .lastOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }
            ?: return
        mutableState.value = OngoingJourneyState.Active(
            current.copy(questions = current.questions - answered),
        )
    }

    override suspend fun dismiss() {
        dismissCount += 1
        mutableState.value = OngoingJourneyState.None
    }

    override suspend fun run() {
        runCount += 1
    }

    override suspend fun verify() {
        verifyCount += 1
    }
}
