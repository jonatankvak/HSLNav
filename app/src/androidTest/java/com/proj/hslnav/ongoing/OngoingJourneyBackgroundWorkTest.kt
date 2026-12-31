package com.proj.hslnav.ongoing

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.core.content.getSystemService
import androidx.hilt.work.HiltWorkerFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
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
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.ongoing.MAX_HOLD_MILLIS
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val JOURNEY_ID = "background-work-test"
private const val NOTIFICATION_DELAY_MILLIS = 500L
private const val NOTIFICATION_TIMEOUT_MILLIS = 5_000L

/** What finishes an **Ongoing Journey** without the app's screens or its service. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class OngoingJourneyBackgroundWorkTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val notificationPermissionRule: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            GrantPermissionRule.grant()
        }

    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var coordinator: OngoingJourneyCoordinator

    @Inject lateinit var repository: OngoingJourneyRepository

    @Inject lateinit var platform: OngoingJourneyPlatform

    @Inject lateinit var clock: DeviceClock

    @Inject lateinit var store: OngoingJourneyStore

    private val verifying = OngoingJourney(
        id = JOURNEY_ID,
        startedAtEpochMillis = 0L,
        phase = OngoingJourneyPhase.Verifying(finishedAtEpochMillis = System.currentTimeMillis()),
    )
    private val ended = verifying.copy(
        phase = OngoingJourneyPhase.Ended.NothingVerified(finishedAtEpochMillis = System.currentTimeMillis()),
    )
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
        runBlocking { store.create(JOURNEY_ID, System.currentTimeMillis()) }
    }

    @After
    fun tearDown() {
        runBlocking { store.delete(JOURNEY_ID) }
    }

    @Test
    fun finishActionWorksAfterTheAppWasClosed_andTheJourneyIsVerifiedOnceOnline() = runBlocking<Unit> {
        coordinator.finishFromNotification()

        assertTrue(repository.state.value.journeyOrNull?.phase is OngoingJourneyPhase.Verifying)
        val online = work(VerificationAttempt.ONLINE)
        assertEquals(NetworkType.CONNECTED, online.constraints.requiredNetworkType)

        testDriver.setInitialDelayMet(online.id)
        assertEquals(WorkInfo.State.ENQUEUED, work(VerificationAttempt.ONLINE).state)
        testDriver.setAllConstraintsMet(online.id)
        awaitEnd()
        awaitWorkState(VerificationAttempt.LAST_ATTEMPT, WorkInfo.State.CANCELLED)
    }

    @Test
    fun theLastAttemptNeedsNoInternet() = runBlocking<Unit> {
        coordinator.finishFromNotification()

        val lastAttempt = work(VerificationAttempt.LAST_ATTEMPT)
        assertEquals(NetworkType.NOT_REQUIRED, lastAttempt.constraints.requiredNetworkType)
        assertTrue(lastAttempt.initialDelayMillis in MAX_HOLD_MILLIS - 60_000L..MAX_HOLD_MILLIS)

        testDriver.setInitialDelayMet(lastAttempt.id)
        awaitEnd()
        awaitWorkState(VerificationAttempt.ONLINE, WorkInfo.State.CANCELLED)
    }

    @Test
    fun openingTheAppAgainKeepsTheWaitingWork_andAJourneyThatIsOverCancelsIt() = runTest {
        val fakeRepository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(verifying))
        val openedCoordinator = OngoingJourneyCoordinator(fakeRepository, platform, clock)
        openedCoordinator.openApp()
        val online = work(VerificationAttempt.ONLINE)
        val lastAttempt = work(VerificationAttempt.LAST_ATTEMPT)

        openedCoordinator.openApp()
        assertEquals(online.id, work(VerificationAttempt.ONLINE).id)
        assertNotEquals(lastAttempt.id, work(VerificationAttempt.LAST_ATTEMPT).id)

        fakeRepository.setState(OngoingJourneyState.Active(ended))
        openedCoordinator.openApp()
        assertEquals(WorkInfo.State.CANCELLED, work(VerificationAttempt.ONLINE).state)
        assertEquals(WorkInfo.State.CANCELLED, work(VerificationAttempt.LAST_ATTEMPT).state)
    }

    @Test
    fun workThatIsLeftOverDoesNotShowTheResultAgain() = runTest {
        platform.showReveal(ended)
        awaitResultShown(true)
        // The player swiped it away and Android closed the app.
        platform.clear(OngoingJourneyAlert.REVEAL)
        awaitResultShown(false)

        assertEquals(ListenableWorker.Result.success(), runWorker(OngoingJourneyState.Active(ended)))

        // Android shows notifications a little later.
        Thread.sleep(NOTIFICATION_DELAY_MILLIS)
        assertFalse(isResultShown())
    }

    @Test
    fun answerActionAnswersTheQuestionAboutItsRide() = runBlocking<Unit> {
        val question = VehicleQuestion(
            MatchedRide(
                RideStatus.ONGOING,
                listOf(
                    rideFrom("A", vehicleNumber = 4, atMillis = 1_000L),
                    rideFrom("B", vehicleNumber = 7, atMillis = 2_000L),
                ),
            ),
        )
        // The notification asks about the last one.
        val rideBefore = VehicleQuestion(
            MatchedRide(
                RideStatus.VERIFIED,
                listOf(
                    rideFrom("C", vehicleNumber = 1, atMillis = 1_000L),
                    rideFrom("D", vehicleNumber = 2, atMillis = 1_000L),
                ),
            ),
        )
        val fakeRepository = FakeOngoingJourneyRepository(
            OngoingJourneyState.Active(
                verifying.copy(
                    phase = OngoingJourneyPhase.Tracking(questions = listOf(rideBefore, question)),
                    rides = listOf(rideBefore.ride, question.ride),
                ),
            ),
        )
        val answerCoordinator = OngoingJourneyCoordinator(fakeRepository, platform, clock)
        val choice = VehicleChoice.Vehicles(listOf(LiveVehicleId(40, 4), LiveVehicleId(40, 7)))

        answerCoordinator.answerFromNotification(rideStartedAtEpochMillis = 2_000L, choice)
        assertEquals(listOf(rideBefore, question), fakeRepository.state.value.journeyOrNull?.questions)

        answerCoordinator.answerFromNotification(rideStartedAtEpochMillis = 1_000L, choice)
        assertEquals(listOf(2_000L to choice, 1_000L to choice), fakeRepository.recordedAnswers)
        assertEquals(listOf(rideBefore), fakeRepository.state.value.journeyOrNull?.questions)
    }

    @Test
    fun workerTriesAgainWhileTheJourneyStillHasToBeVerified() = runTest {
        assertEquals(ListenableWorker.Result.retry(), runWorker(OngoingJourneyState.Active(verifying)))
        assertEquals(ListenableWorker.Result.success(), runWorker(OngoingJourneyState.None))
    }

    /** Opens the app until it has done what the current journey needs, and leaves it for a dialog. */
    private suspend fun OngoingJourneyCoordinator.openApp() = coroutineScope {
        onForegroundStarted()
        val onScreen = launch(start = CoroutineStart.UNDISPATCHED) { keepRunning() }
        onScreen.cancelAndJoin()
    }

    private fun rideFrom(stop: String, vehicleNumber: Int, atMillis: Long): Ride {
        val location = TransitLocation(
            id = stop,
            name = stop,
            position = GeoPoint(latitude = 60.17, longitude = 24.94),
            kind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.TRAM),
        )
        val vehicle = RideVehicle(
            id = LiveVehicleId(40, vehicleNumber),
            mode = TransitMode.TRAM,
            routeId = "HSL:1004",
            routeName = "4",
            directionId = 0,
            tripId = "trip-$vehicleNumber",
            serviceDate = LocalDate.of(2026, 12, 27),
        )
        return Ride(vehicle = vehicle, stops = listOf(RideStop(VehicleTripStop(location, null), atMillis)))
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
                    coordinator = OngoingJourneyCoordinator(FakeOngoingJourneyRepository(state), platform, clock),
                )
        }
        return TestListenableWorkerBuilder<VerifyOngoingJourneyWorker>(context)
            .setWorkerFactory(factory)
            .build()
            .doWork()
    }

    private fun awaitResultShown(expected: Boolean) {
        val giveUpAt = SystemClock.elapsedRealtime() + NOTIFICATION_TIMEOUT_MILLIS
        while (isResultShown() != expected && SystemClock.elapsedRealtime() < giveUpAt) Thread.sleep(50)
        assertEquals(expected, isResultShown())
    }

    private fun isResultShown(): Boolean =
        checkNotNull(context.getSystemService<NotificationManager>()).activeNotifications
            .any { it.id == OngoingJourneyAlert.REVEAL.notificationId }

    private fun work(attempt: VerificationAttempt): WorkInfo =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(attempt.workName).get().single()

    private suspend fun awaitEnd() = withTimeout(10_000) {
        repository.state.first { it.journeyOrNull?.phase is OngoingJourneyPhase.Ended }
    }

    private suspend fun awaitWorkState(attempt: VerificationAttempt, expected: WorkInfo.State) = withTimeout(10_000) {
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(attempt.workName)
            .first { infos -> infos.singleOrNull()?.state == expected }
    }
}
