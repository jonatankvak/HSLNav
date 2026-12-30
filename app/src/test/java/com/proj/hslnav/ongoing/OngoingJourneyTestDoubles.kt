package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Remembers what is on the screen and which work waits, as Android does. */
internal class FakeOngoingJourneyPlatform(
    var hasLocationPermission: Boolean = true,
) : OngoingJourneyPlatform {
    var startTrackingHostCount: Int = 0
        private set
    var isPausedOnScreen: Boolean = false
        private set
    var onShowQuestion: () -> Unit = {}
    var questionOnScreen: QuestionAlert? = null
        private set
    var revealOnScreen: OngoingJourney? = null
        private set
    val shownOngoing: MutableList<OngoingJourney> = mutableListOf()
    val shownQuestions: MutableList<QuestionAlert> = mutableListOf()
    val shownReveals: MutableList<OngoingJourney> = mutableListOf()

    /** Every request, also those that changed nothing because one was waiting already. */
    val requests: MutableList<VerificationRequest> = mutableListOf()
    val waitingWork: MutableMap<VerificationAttempt, VerificationRequest> = mutableMapOf()
    var cancelVerificationCount: Int = 0
        private set

    override fun hasLocationAccess(): Boolean = hasLocationPermission

    override fun startTrackingHost() {
        startTrackingHostCount += 1
    }

    override fun showOngoing(journey: OngoingJourney) {
        shownOngoing += journey
    }

    override fun showQuestion(alert: QuestionAlert) {
        onShowQuestion()
        shownQuestions += alert
        questionOnScreen = alert
    }

    override fun isLastTimeQuestionOnScreen(): Boolean = questionOnScreen?.isLastTime == true

    override fun showReveal(journey: OngoingJourney) {
        shownReveals += journey
        revealOnScreen = journey
    }

    override fun showPaused() {
        isPausedOnScreen = true
    }

    override fun clear(alert: OngoingJourneyAlert) = when (alert) {
        OngoingJourneyAlert.PAUSED -> isPausedOnScreen = false
        OngoingJourneyAlert.QUESTION -> questionOnScreen = null
        OngoingJourneyAlert.REVEAL -> revealOnScreen = null
    }

    override fun enqueueVerification(request: VerificationRequest) {
        requests += request
        if (request.replacesWaiting || request.attempt !in waitingWork) waitingWork[request.attempt] = request
    }

    override fun cancelVerification() {
        cancelVerificationCount += 1
        waitingWork.clear()
    }
}

/** Runs and verifies as the test says. */
internal class ScriptedOngoingJourneyRepository(
    stateFlow: MutableStateFlow<OngoingJourneyState>,
    private val onRun: suspend () -> Unit = {},
    private val onVerify: suspend () -> Unit = {},
) : OngoingJourneyRepository {
    override val state: StateFlow<OngoingJourneyState> = stateFlow.asStateFlow()

    override suspend fun start(): Result<Unit> = Result.success(Unit)

    override suspend fun finish() = Unit

    override suspend fun answer(rideStartedAtEpochMillis: Long, choice: VehicleChoice) = Unit

    override suspend fun dismiss() = Unit

    override suspend fun run() = onRun()

    override suspend fun verify() = onVerify()
}
