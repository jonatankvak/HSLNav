package com.proj.hslnav.ongoing

import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestDriver
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.proj.hslnav.core.data.ongoing.MAX_HOLD_MILLIS
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.OngoingJourneyTracker
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourneyInfo
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val JOURNEY_ID = "background-work-test"

/** What finishes an **Ongoing Journey** without the app's screens or its service. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class OngoingJourneyBackgroundWorkTest {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var actions: OngoingJourneyActions

    @Inject lateinit var repository: OngoingJourneyRepository

    @Inject lateinit var tracker: OngoingJourneyTracker

    @Inject lateinit var notifications: OngoingJourneyNotifications

    @Inject lateinit var foregroundState: AppForegroundState

    @Inject lateinit var store: OngoingJourneyStore

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var testDriver: TestDriver

    /** Saves a journey that nothing has loaded yet, as after Android closed the app. */
    @Before
    fun setUp() {
        hiltRule.inject()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setWorkerFactory(workerFactory).build(),
        )
        testDriver = checkNotNull(WorkManagerTestInitHelper.getTestDriver(context))
        runBlocking { store.create(StoredOngoingJourneyInfo(JOURNEY_ID, System.currentTimeMillis(), null, null)) }
    }

    @After
    fun tearDown() {
        runBlocking { store.delete(JOURNEY_ID) }
    }

    @Test
    fun finishActionWorksAfterTheAppWasClosed_andTheJourneyIsVerifiedOnceOnline() = runBlocking<Unit> {
        actions.finish()

        assertEquals(OngoingJourneyPhase.VERIFYING, repository.state.value.journeyOrNull?.phase)
        val online = work(JourneyVerificationWork.ONLINE)
        assertEquals(NetworkType.CONNECTED, online.constraints.requiredNetworkType)

        testDriver.setInitialDelayMet(online.id)
        assertEquals(WorkInfo.State.ENQUEUED, work(JourneyVerificationWork.ONLINE).state)
        testDriver.setAllConstraintsMet(online.id)
        awaitEnd()
    }

    @Test
    fun withoutInternetTheJourneyEndsWhenTheHoldIsOver() = runBlocking<Unit> {
        actions.finish()

        val lastAttempt = work(JourneyVerificationWork.LAST_ATTEMPT)
        assertEquals(NetworkType.NOT_REQUIRED, lastAttempt.constraints.requiredNetworkType)
        assertTrue(lastAttempt.initialDelayMillis in MAX_HOLD_MILLIS - 60_000L..MAX_HOLD_MILLIS)

        testDriver.setInitialDelayMet(lastAttempt.id)
        awaitEnd()
        assertEquals(WorkInfo.State.ENQUEUED, work(JourneyVerificationWork.ONLINE).state)
    }

    @Test
    fun workerTriesAgainWhileTheJourneyStillHasToBeVerified() = runTest {
        val verifying = OngoingJourney(JOURNEY_ID, 0L, 1L, OngoingJourneyPhase.VERIFYING)

        assertEquals(ListenableWorker.Result.retry(), runWorker(OngoingJourneyState.Active(verifying)))
        assertEquals(ListenableWorker.Result.success(), runWorker(OngoingJourneyState.None))
    }

    private suspend fun runWorker(state: OngoingJourneyState): ListenableWorker.Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ) =
                VerifyOngoingJourneyWorker(
                    context = appContext,
                    params = workerParameters,
                    tracker = tracker,
                    repository = FakeOngoingJourneyRepository(state),
                    notifications = notifications,
                    foregroundState = foregroundState,
                )
        }
        return TestListenableWorkerBuilder<VerifyOngoingJourneyWorker>(context)
            .setWorkerFactory(factory)
            .build()
            .doWork()
    }

    private fun work(name: String): WorkInfo =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().single()

    private suspend fun awaitEnd() = withTimeout(10_000) {
        repository.state.first { it.journeyOrNull?.phase == OngoingJourneyPhase.ENDED }
    }
}
