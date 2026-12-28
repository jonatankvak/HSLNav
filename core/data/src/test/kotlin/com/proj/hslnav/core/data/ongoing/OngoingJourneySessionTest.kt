package com.proj.hslnav.core.data.ongoing

import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OngoingJourneySessionTest {
    private val store = InMemoryOngoingJourneyStore()

    @Test
    fun changesNeverRunOnTheCallersThread() = runTest {
        val background = StandardTestDispatcher(testScheduler, name = "background")
        val session = OngoingJourneySession(OngoingJourneySaver(store), background)
        session.begin(OngoingJourneyLog(id = "live", startedAtEpochMillis = 0))

        assertSame(background, session.edit { currentCoroutineContext()[ContinuationInterceptor] })
    }

    @Test
    fun aChangeThatWaitsForItsTurnIsNotLostWithTheScreen() = runTest {
        val session = OngoingJourneySession(OngoingJourneySaver(store), StandardTestDispatcher(testScheduler))
        session.begin(OngoingJourneyLog(id = "live", startedAtEpochMillis = 0))
        launch(start = CoroutineStart.UNDISPATCHED) { session.edit { delay(1_000) } }

        val screen = launch(start = CoroutineStart.UNDISPATCHED) { session.edit { finishTracking(atMillis = 5_000) } }
        screen.cancel()
        advanceUntilIdle()

        assertEquals(OngoingJourneyPhase.VERIFYING, session.phase)
    }

    @Test
    fun theFirstChangeAfterARestartLoadsTheSavedJourney() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        OngoingJourneySession(OngoingJourneySaver(store), dispatcher)
            .begin(OngoingJourneyLog(id = "live", startedAtEpochMillis = 0))

        val afterRestart = OngoingJourneySession(OngoingJourneySaver(store), dispatcher)

        assertEquals("live", afterRestart.edit { it.id })
    }
}
