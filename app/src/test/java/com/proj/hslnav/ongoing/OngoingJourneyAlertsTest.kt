package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.testing.fakes.FakeClock
import com.proj.hslnav.core.testing.fixtures.sampleAskingPhase
import com.proj.hslnav.core.testing.fixtures.sampleJourneyWithQuestions
import com.proj.hslnav.core.testing.fixtures.sampleTramRide
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L

/** Which notifications [OngoingJourneyCoordinator] shows while it tracks, and which make a sound. */
@OptIn(ExperimentalCoroutinesApi::class)
class OngoingJourneyAlertsTest {
    private val state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Loading)
    private val platform = FakeOngoingJourneyPlatform()
    private val coordinator = newCoordinator()
    private val tram4 = sampleTramRide("4", "A", "B")
    private val tram7 = sampleTramRide("7", "A", "C")
    private val tram10 = sampleTramRide("10", "A", "C")

    @Test
    fun aQuestionThatChangesIsShownAgainWithoutSound() = runTest {
        track()
        // Without tram 10, the ride starts a little later.
        val early = sampleTramRide("10", "A", "C", startedAtEpochMillis = -5_000L)
        assertFalse(ask(listOf(tram4, early)).isSilent())

        val changed = listOf(sampleTramRide("4", "A", "B", "D"), sampleTramRide("7", "A", "B", "E"))
        assertTrue(ask(changed).isSilent())

        assertNull(ask())
        assertNull(platform.questionOnScreen)
        assertFalse("the question before was answered", ask(changed).isSilent())
    }

    @Test
    fun aQuestionThatLooksTheSameIsNotShownAgain() = runTest {
        track()
        ask(listOf(tram4, tram10))

        assertNull("another best match", ask(listOf(tram10, tram4)))
        assertNotNull(platform.questionOnScreen)
    }

    @Test
    fun aQuestionAboutOtherVehiclesMakesASound() = runTest {
        track()
        ask(listOf(tram4, tram10))

        assertTrue(ask(listOf(sampleTramRide("1", "C", "D"), sampleTramRide("3", "C", "E"))).makesSound())
    }

    @Test
    fun theNextRideIsAskedAboutWhileTheQuestionBeforeIsOpen() = runTest {
        track()
        val first = listOf(tram4, tram10)
        ask(first)

        assertTrue(ask(first, wayBack(startedAtEpochMillis = 10 * MINUTE)).makesSound())
        assertTrue("already asked", ask(first).isSilent())
    }

    @Test
    fun theNextRideWithTheSameVehiclesMakesASoundWhenTheRideBeforeHasBecomeClear() = runTest {
        track()
        ask(listOf(tram4, tram10))

        val soonAfter = sampleJourneyWithQuestions(
            undecided = listOf(wayBack(startedAtEpochMillis = 5 * MINUTE)),
            decided = listOf(tram4),
        )
        assertTrue(questionShownFor(soonAfter).makesSound())
    }

    @Test
    fun aRideThatStartsMoreThanTenMinutesLaterIsAnotherOne() = runTest {
        track()
        ask(listOf(tram4, tram10))
        assertTrue(ask(wayBack(startedAtEpochMillis = 10 * MINUTE)).isSilent())

        assertTrue(ask(wayBack(startedAtEpochMillis = 20 * MINUTE + 1)).makesSound())
    }

    @Test
    fun theLastTimeBeforeTheRevealMakesASoundOnce() = runTest {
        track()
        val rides = listOf(tram4, tram10)
        ask(rides)

        assertNull(ask(rides, phase = ::verifying))
        assertTrue(ask(rides, phase = ::sampleAskingPhase).makesSound())
        assertTrue(ask(listOf(tram4, tram7), phase = ::sampleAskingPhase).isSilent())
    }

    @Test
    fun afterAndroidClosedTheApp_onlyTheLastTimeMakesASoundAgain() = runTest {
        var tracking = track()
        val rides = listOf(tram4, tram10)
        ask(rides)

        suspend fun askAfterRestart(phase: (List<VehicleQuestion>) -> OngoingJourneyPhase): QuestionAlert? {
            tracking.cancel()
            tracking.join()
            state.value = OngoingJourneyState.Loading
            tracking = track(newCoordinator())
            return ask(rides, phase = phase).also {
                assertFalse("Android decides, because it knows if a question is on the screen", it.isSilent())
            }
        }

        assertFalse(askAfterRestart(::verifying).makesSound())
        assertTrue(askAfterRestart(::sampleAskingPhase).makesSound())
        assertFalse(askAfterRestart(::sampleAskingPhase).makesSound())
    }

    @Test
    fun thereAreNoAlertsWhileTheAppIsOnScreen_andLeavingWithoutAnAnswerAsksAgain() = runTest {
        track()
        val rides = listOf(tram4, tram10)
        ask(rides, phase = ::sampleAskingPhase)

        coordinator.onForegroundStarted()
        assertNull(platform.questionOnScreen)
        assertNull(ask(listOf(tram4, tram7), phase = ::sampleAskingPhase))
        coordinator.onForegroundStopped(isChangingConfigurations = true)
        assertNull("still on screen after a rotation", platform.questionOnScreen)

        coordinator.onForegroundStopped(isChangingConfigurations = false)
        assertTrue("the player left without an answer", platform.questionOnScreen.makesSound())
    }

    @Test
    fun theRevealIsShownOnce_andAgainWhenThePlayerLeavesWithoutSeeingIt() = runTest {
        track()
        val ended = sampleJourneyWithQuestions(emptyList(), { OngoingJourneyPhase.Ended.Accepted(MINUTE, "1") })

        emit(ended.copy(phase = verifying()))
        assertNull(platform.revealOnScreen)
        emit(ended)
        emit(ended.copy(isOffline = true))
        assertEquals(listOf(ended), platform.shownReveals)

        val next = ended.copy(id = "next", phase = OngoingJourneyPhase.Ended.Accepted(MINUTE, "2"))
        emit(next)
        assertEquals(listOf(ended, next), platform.shownReveals)

        coordinator.onForegroundStarted()
        assertNull(platform.revealOnScreen)
        coordinator.onForegroundStopped(isChangingConfigurations = false)
        assertEquals(next, platform.revealOnScreen)
    }

    @Test
    fun thePausedNotificationStaysWhenTrackingStopsInTheBackground() = runTest {
        state.value = OngoingJourneyState.Active(sampleJourneyWithQuestions(emptyList()))
        val tracking = track()
        coordinator.onServiceForegroundDenied(isLatestStart = { true })

        tracking.cancel()
        runCurrent()

        assertTrue(platform.isPausedOnScreen)
    }

    @Test
    fun aJourneyThatIsGoneTakesItsAlertsWithIt() = runTest {
        track()
        ask(listOf(tram4, tram10))
        assertNotNull(platform.questionOnScreen)
        state.value = OngoingJourneyState.None
        coordinator.onForegroundStopped(isChangingConfigurations = false)
        assertNull(platform.questionOnScreen)

        emit(sampleJourneyWithQuestions(emptyList(), { OngoingJourneyPhase.Ended.NothingVerified(MINUTE) }))
        assertNotNull(platform.revealOnScreen)
        state.value = OngoingJourneyState.None
        coordinator.onForegroundStopped(isChangingConfigurations = false)
        assertNull(platform.revealOnScreen)
    }

    @Test
    fun aHostThatHadToWaitShowsTheJourneyAsItIsNow() {
        val ended = sampleJourneyWithQuestions(emptyList(), { OngoingJourneyPhase.Ended.Accepted(MINUTE, "1") })

        changeJourneyWhileHostWaits(ended) { coordinator.onForegroundStopped(isChangingConfigurations = false) }

        assertNull(platform.questionOnScreen)
        assertEquals(ended, platform.revealOnScreen)
    }

    @Test
    fun aHostThatHadToWaitDoesNotPauseAJourneyThatWasFinished() {
        val finished = sampleJourneyWithQuestions(emptyList(), ::verifying)

        changeJourneyWhileHostWaits(finished) {
            runBlocking { coordinator.onServiceForegroundDenied(isLatestStart = { true }) }
        }

        assertFalse(platform.isPausedOnScreen)
    }

    @Test
    fun thePausedNotificationGoesAwayWhenTheOpenAppContinuesTheJourney() = runTest {
        state.value = OngoingJourneyState.Active(sampleJourneyWithQuestions(emptyList()))
        coordinator.onForegroundStarted()
        coordinator.onServiceForegroundDenied(isLatestStart = { true })
        assertTrue(platform.isPausedOnScreen)

        backgroundScope.launch { coordinator.keepRunning() }
        runCurrent()

        assertFalse(platform.isPausedOnScreen)
    }

    @Test
    fun theOngoingNotificationChangesOnlyWhenItLooksDifferent() = runTest {
        track()
        val journey = sampleJourneyWithQuestions(listOf(listOf(tram4, tram10)))
        val verifying = journey.copy(phase = verifying())

        emit(journey)
        emit(journey.copy(phase = OngoingJourneyPhase.Tracking()))
        emit(verifying)

        assertEquals(listOf(journey, verifying), platform.shownOngoing)
    }

    @Test
    fun theNotificationTheServiceStartsWithIsNotPostedAgain() = runTest {
        val journey = sampleJourneyWithQuestions(emptyList())
        state.value = OngoingJourneyState.Active(journey)
        val shownByService = mutableListOf<OngoingJourney?>()
        coordinator.showInitialNotification { shownByService += it }

        track()
        assertEquals(listOf<OngoingJourney?>(journey), shownByService)
        assertTrue(platform.shownOngoing.isEmpty())

        val verifying = journey.copy(phase = verifying())
        emit(verifying)
        assertEquals(listOf(verifying), platform.shownOngoing)
    }

    @Test
    fun aServiceThatStartsBeforeTheJourneyIsLoadedShowsItOnceLoaded() = runTest {
        val journey = sampleJourneyWithQuestions(emptyList())
        state.value = OngoingJourneyState.Active(journey)
        coordinator.showInitialNotification {}

        // The notification from before is gone, so what it showed must not count.
        state.value = OngoingJourneyState.Loading
        coordinator.showInitialNotification { assertNull(it) }
        track()
        emit(journey)

        assertEquals(listOf(journey), platform.shownOngoing)
    }

    @Test
    fun aNotificationThatAndroidRefusedDoesNotCountAsShown() = runTest {
        val journey = sampleJourneyWithQuestions(emptyList())
        state.value = OngoingJourneyState.Active(journey)
        assertThrows(SecurityException::class.java) {
            coordinator.showInitialNotification { throw SecurityException("no location access") }
        }

        track()

        assertEquals(listOf(journey), platform.shownOngoing)
    }

    /** Remembers nothing yet, as after Android closed the app. What is on the screen stays. */
    private fun newCoordinator() = OngoingJourneyCoordinator(
        repository = ScriptedOngoingJourneyRepository(state, onRun = { awaitCancellation() }),
        platform = platform,
        clock = FakeClock { 0L },
    )

    /** Calls [host] while another one still shows a question, and changes the journey to [next] before it can go on. */
    private fun changeJourneyWhileHostWaits(next: OngoingJourney, host: () -> Unit) {
        val isShowing = CountDownLatch(1)
        val canGoOn = CountDownLatch(1)
        platform.onShowQuestion = {
            isShowing.countDown()
            canGoOn.await(5, TimeUnit.SECONDS)
        }
        state.value = OngoingJourneyState.Active(sampleJourneyWithQuestions(listOf(listOf(tram4, tram10))))
        val first = thread { coordinator.onForegroundStopped(isChangingConfigurations = false) }
        assertTrue(isShowing.await(5, TimeUnit.SECONDS))
        val second = thread { host() }
        val giveUpAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (second.state != Thread.State.BLOCKED && System.nanoTime() < giveUpAt) Thread.sleep(1)
        assertEquals("waits for the first one", Thread.State.BLOCKED, second.state)

        state.value = OngoingJourneyState.Active(next)
        canGoOn.countDown()
        first.join()
        second.join()
    }

    private fun TestScope.track(by: OngoingJourneyCoordinator = coordinator): Job {
        val job = backgroundScope.launch { by.runTracking() }
        runCurrent()
        return job
    }

    private fun TestScope.emit(journey: OngoingJourney) {
        state.value = OngoingJourneyState.Active(journey)
        runCurrent()
    }

    private fun verifying(questions: List<VehicleQuestion> = emptyList()) =
        OngoingJourneyPhase.Verifying(MINUTE, questions)

    /** The same trams in the other direction. */
    private fun wayBack(startedAtEpochMillis: Long) = listOf(
        sampleTramRide("4", "B", "A", startedAtEpochMillis = startedAtEpochMillis),
        sampleTramRide("10", "B", "C", startedAtEpochMillis = startedAtEpochMillis),
    )

    /** @param rides one list for each ride with a question. */
    private fun TestScope.ask(
        vararg rides: List<Ride>,
        phase: (List<VehicleQuestion>) -> OngoingJourneyPhase = OngoingJourneyPhase::Tracking,
    ): QuestionAlert? = questionShownFor(sampleJourneyWithQuestions(rides.toList(), phase))

    /** Null when no question was shown because of [journey]. */
    private fun TestScope.questionShownFor(journey: OngoingJourney): QuestionAlert? {
        val shownBefore = platform.shownQuestions.size
        emit(journey)
        return platform.shownQuestions.drop(shownBefore).singleOrNull()
    }

    private fun QuestionAlert?.isSilent(): Boolean = checkNotNull(this) { "no question was shown" }.isSilent

    /** Also while a question is still on the screen. */
    private fun QuestionAlert?.makesSound(): Boolean = !isSilent() && this?.onlyAlertOnce == false
}
