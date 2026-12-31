package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.TestStop
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.passenger
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.withPositionsOf
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.database.InMemoryDatabaseRule
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OngoingJourneyLifecycleTest {
    @get:Rule
    val database = InMemoryDatabaseRule(Dispatchers.Unconfined)

    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
    private val onTram = tram.passenger(boarding = 1, exit = 4)

    @Test
    fun answerRecoversAskingAndAcceptsOfflineAfterProcessDeath() = runTest {
        val world = undecidedWorld()
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Asking>()
        val question = checkNotNull(world.journey).questions.single()
        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.killApp()
        world.isOnline = false
        world.openApp(isTracking = false)
        world.repository.answer(question.rideStartedAtEpochMillis, choiceOf(chosen))

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals("10", world.journeys.savedJourneys.single().rides.single().vehicle?.routeName)
    }

    @Test
    fun answerAfterProcessDeathPast24HourHoldSettlesWithoutApplyingStaleChoice() = runTest {
        val world = undecidedWorld()
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Asking>()
        val question = checkNotNull(world.journey).questions.single()
        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.killApp()
        world.isOnline = false
        world.goTo(world.second + 24 * 3_600 + 60)
        world.openApp(isTracking = false)
        world.repository.answer(question.rideStartedAtEpochMillis, choiceOf(chosen))

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertNull(world.journeys.savedJourneys.single().rides.single().vehicle)
    }

    @Test
    fun inMemoryAnswerPast24HourHoldSettlesSingleQuestionWithoutApplyingStaleChoice() = runTest {
        val world = undecidedWorld()
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Asking>()
        val question = checkNotNull(world.journey).questions.single()
        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.goTo(world.second + 24 * 3_600 + 60)
        world.repository.answer(question.rideStartedAtEpochMillis, choiceOf(chosen))

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertNull(world.journeys.savedJourneys.single().rides.single().vehicle)
    }

    @Test
    fun inMemoryAnswerPast24HourHoldSettlesMultiQuestionWithoutApplyingStaleChoice() = runTest {
        val world = twoUndecidedRidesWorld()
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Asking>()
        assertEquals(2, checkNotNull(world.journey).questions.size)
        val firstQuestion = checkNotNull(world.journey).questions.first()
        val firstChosen = firstQuestion.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.goTo(world.second + 24 * 3_600 + 60)
        world.repository.answer(firstQuestion.rideStartedAtEpochMillis, choiceOf(firstChosen))

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals(listOf(null, null), world.journeys.savedJourneys.single().rides.map { it.vehicle })
    }

    @Test
    fun answerAfterProcessDeathWhileAnotherRideIsPendingRecordsChoiceAndStaysVerifying() = runTest {
        val ride1Local = TestVehicle(stopsEvery(spacing = 400, count = 6), route = "4", number = 1)
        val ride1Express = expressOf(ride1Local, startSecond = 60, route = "10", number = 2)
        val ride2Start = ride1Local.arrivesAt(4) + 180
        val ride2 = TestVehicle(
            stopsEvery(spacing = 400, count = 6, prefix = "B", north = 500.0),
            startSecond = ride2Start,
            route = "7",
            number = 3,
        )
        val transferAt = ride1Local.arrivesAt(4) + 90
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { second ->
                ride1Local.sightings(second..second) +
                    ride1Express.withPositionsOf(ride1Local, second..second) +
                    ride2.sightings(second..second)
            },
            player = { second ->
                if (second < transferAt) {
                    ride1Local.passenger(boarding = 0, exit = 4)(second)
                } else {
                    ride2.passenger(boarding = 0, exit = 4)(second)
                }
            },
        )
        world.start()
        world.goTo(ride2.leaves(2) + 10)
        world.isOnline = false
        world.goTo(ride2.arrivesAt(4) + 90)
        world.finish()
        world.goTo(ride2.arrivesAt(4) + 150)

        world.assertPhase<OngoingJourneyPhase.Verifying>()
        assertTrue(checkNotNull(world.journey).rides.any { it.status == RideStatus.PENDING })
        val ride1Question = checkNotNull(world.journey).questions.single()
        val chosen = ride1Question.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.killApp()
        world.openApp(isTracking = false)
        world.repository.answer(ride1Question.rideStartedAtEpochMillis, choiceOf(chosen))

        world.assertPhase<OngoingJourneyPhase.Verifying>()
        assertEquals(emptyList<VehicleQuestion>(), world.journey?.questions)

        world.isOnline = true
        world.verifyAgain()
        world.goTo(world.second + 120)

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals(
            listOf("10", "7"),
            world.journeys.savedJourneys.single().rides.map { it.vehicle?.routeName },
        )
    }

    @Test
    fun answerAfterProcessDeathWhileTrackingRecordsChoiceAndStaysTracking() = runTest {
        val world = undecidedWorld(isOnBoard = true)
        val question = checkNotNull(world.journey).questions.single()
        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.killApp()
        world.openApp(isTracking = false)
        world.repository.answer(question.rideStartedAtEpochMillis, choiceOf(chosen))

        world.assertPhase<OngoingJourneyPhase.Tracking>()
        assertEquals(emptyList<VehicleQuestion>(), world.journey?.questions)
        assertEquals(chosen?.id, world.journey?.currentVehicle?.id)
    }

    @Test
    fun multiQuestionAnswerAfterProcessDeathTransitionsVerifyingToAskingToEnded() = runTest {
        val world = twoUndecidedRidesWorld()
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Asking>()
        val questions = checkNotNull(world.journey).questions
        assertEquals(2, questions.size)
        val firstChosen = questions[0].options.first { it.vehicle?.routeName == "10" }.vehicle
        val secondChosen = questions[1].options.first { it.vehicle?.routeName == "20" }.vehicle

        world.killApp()
        world.isOnline = false
        world.openApp(isTracking = false)
        world.repository.answer(questions[0].rideStartedAtEpochMillis, choiceOf(firstChosen))

        world.assertPhase<OngoingJourneyPhase.Asking>()
        assertEquals(1, checkNotNull(world.journey).questions.size)

        world.repository.answer(questions[1].rideStartedAtEpochMillis, choiceOf(secondChosen))

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals(
            listOf("10", "20"),
            world.journeys.savedJourneys.single().rides.map { it.vehicle?.routeName },
        )
    }

    @Test
    fun duplicateNotSureTapOnFirstRideDoesNotAnswerSecondRide() = runTest {
        val world = twoUndecidedRidesWorld()
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Asking>()
        val questions = checkNotNull(world.journey).questions
        assertEquals(2, questions.size)

        // Rapid double-tap on "Not sure" for Ride 1 must leave Ride 2 unanswered in Asking.
        world.repository.answer(questions[0].rideStartedAtEpochMillis, VehicleChoice.NotSure)
        world.repository.answer(questions[0].rideStartedAtEpochMillis, VehicleChoice.NotSure)

        world.assertPhase<OngoingJourneyPhase.Asking>()
        assertEquals(
            listOf(questions[1].rideStartedAtEpochMillis),
            checkNotNull(world.journey).questions.map { it.rideStartedAtEpochMillis },
        )
        assertTrue(world.journeys.savedJourneys.isEmpty())
        assertEquals(1, world.diagnostics.events.filterIsInstance<DiagnosticEvent.QuestionsAsked>().size)
    }

    @Test
    fun concurrentFinishDuringAnswerMatchOnOngoingRideRetriesAndSavesRide() = runTest {
        val local = TestVehicle(stopsEvery(spacing = 400, count = 6), route = "4", number = 1)
        val express = expressOf(local, startSecond = 60, route = "10", number = 2)
        var triggerFinishOnMatch = false
        val matchedPhases = mutableListOf<String>()
        lateinit var world: OngoingJourneyWorld
        var finishJob: Job? = null
        world = OngoingJourneyWorld(
            test = this,
            sightings = { local.sightings(it..it) + express.withPositionsOf(local, it..it) },
            player = local.passenger(boarding = 0, exit = 4),
            onDiagnosticEvent = { event ->
                if (event is DiagnosticEvent.RidesMatched && triggerFinishOnMatch) {
                    matchedPhases += event.phase
                    if (event.phase == "TRACKING" && finishJob == null) {
                        finishJob = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                            world.repository.finish()
                        }
                    }
                }
            },
        )
        world.start()
        // At stop 4 while still on board: ride is ONGOING before finish() and VERIFIED once finish() runs.
        world.goTo(local.arrivesAt(4) + 5)
        assertEquals(RideStatus.ONGOING, checkNotNull(world.journey).rides.single().status)
        val question = checkNotNull(world.journey).questions.single()
        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle

        // Restart without running so latestMatches is null, forcing answer() to run match() outside the lock.
        world.killApp()
        world.openApp(isTracking = false)
        triggerFinishOnMatch = true

        world.repository.answer(question.rideStartedAtEpochMillis, choiceOf(chosen))
        finishJob?.join()

        assertEquals(listOf("TRACKING", "VERIFYING"), matchedPhases)
        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals("10", world.journeys.savedJourneys.single().rides.single().vehicle?.routeName)
    }

    @Test
    fun aJourneyStartedWhileTheLastOneWasLookingForVehiclesIsNotEnded() = runTest {
        val world = undecidedWorld()
        // Long enough after the ride that being offline does not make it a Pending Ride again.
        world.goTo(world.second + 120)
        world.isOnline = false
        world.goTo(world.second + 20)
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Verifying>()

        val question = checkNotNull(world.journey).questions.single()
        world.repository.answer(question.rideStartedAtEpochMillis, VehicleChoice.NotSure)
        world.assertPhase<OngoingJourneyPhase.Ended>()
        world.repository.dismiss()
        world.start()
        val next = checkNotNull(world.journey).id
        world.goTo(world.second + 60)

        assertEquals(next, world.journey?.id)
        world.assertPhase<OngoingJourneyPhase.Tracking>()
    }

    @Test
    fun vehiclesThatAreSeenAfterTheJourneyEndedAreNotSaved() = runTest {
        val world = undecidedWorld(stopCount = 12)
        world.goTo(world.second + 120)
        world.isOnline = false
        world.goTo(world.second + 20)
        world.finish()
        val question = checkNotNull(world.journey).questions.single()
        world.repository.answer(question.rideStartedAtEpochMillis, VehicleChoice.NotSure)
        world.assertPhase<OngoingJourneyPhase.Ended>()

        // The vehicles drive on, and the feed is still open for a moment.
        world.isOnline = true
        world.goTo(world.second + 120)
        world.verifyAgain()

        assertTrue(checkNotNull(world.store.saved).sightings.isEmpty())
    }

    @Test
    fun anAnswerThatEndsTheJourneyAlsoEndsLookingForVehicles() = runTest {
        val world = undecidedWorld()
        world.goTo(world.second + 120)
        world.isOnline = false
        world.goTo(world.second + 20)
        world.finish()
        val question = checkNotNull(world.journey).questions.single()
        world.repository.answer(question.rideStartedAtEpochMillis, VehicleChoice.NotSure)
        world.assertPhase<OngoingJourneyPhase.Ended>()
        world.goTo(world.second + 2)

        world.repository.dismiss()
        world.start()
        world.goTo(world.second + 20)

        assertTrue("the next journey is recorded", checkNotNull(world.store.saved).fixes.isNotEmpty())
    }

    @Test
    fun answerStillMatchesWhenRideStartShiftsSlightly() = runTest {
        val world = undecidedWorld(isOnBoard = true)
        val question = checkNotNull(world.journey).questions.single()
        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.repository.answer(question.rideStartedAtEpochMillis + 30_000L, choiceOf(chosen))

        assertEquals(emptyList<VehicleQuestion>(), world.journey?.questions)
        assertEquals(chosen?.id, world.journey?.currentVehicle?.id)
    }

    @Test
    fun observingStateAfterRestartLoadsSavedJourneyAutomatically() = runTest {
        val world = OngoingJourneyWorld(this, { second -> tram.sightings(second..second) }, onTram)
        world.start()
        val id = checkNotNull(world.journey).id

        world.killApp()
        world.openApp(isTracking = false)
        assertEquals(OngoingJourneyState.Loading, world.repository.state.value)

        val loaded = world.repository.state.first { it !is OngoingJourneyState.Loading }
        assertEquals(id, loaded.journeyOrNull?.id)
        assertTrue(loaded.journeyOrNull?.phase is OngoingJourneyPhase.Tracking)
    }

    @Test
    fun commandsRunOnInjectedBackgroundDispatcherAndSurviveCallerCancellation() = runTest {
        val background = StandardTestDispatcher(testScheduler, name = "background")
        var observedInterceptor: ContinuationInterceptor? = null
        var holdCreate = true
        val innerStore = InMemoryOngoingJourneyStore()
        val store = object : OngoingJourneyStore by innerStore {
            override suspend fun create(journeyId: String, startedAtEpochMillis: Long) {
                observedInterceptor = currentCoroutineContext()[ContinuationInterceptor]
                if (holdCreate) delay(1_000)
                innerStore.create(journeyId, startedAtEpochMillis)
            }
        }
        val feed = object : LiveVehicleRepository {
            override fun observeNearbyVehicles(
                playerPositions: Flow<GeoPoint>,
                followedVehicles: Flow<Set<LiveVehicleId>>,
            ): Flow<LiveVehicles> = emptyFlow()

            override fun observeVehicle(id: LiveVehicleId): Flow<LiveVehicles> = emptyFlow()
        }
        val clock = object : DeviceClock() {
            override fun nowMillis(): Long = testScheduler.currentTime

            override fun elapsedMillis(): Long = testScheduler.currentTime
        }
        fun createRepository(backingStore: OngoingJourneyStore): OngoingJourneyRepository =
            DefaultOngoingJourneyRepository(
                backingStore,
                database.journeys,
                FakeLocationRepository(),
                feed,
                clock,
                FakeDiagnostics(),
                background,
                backgroundScope,
            )

        val repository = createRepository(store)
        val startJob = launch(start = CoroutineStart.UNDISPATCHED) { repository.start() }
        val finishScreen = launch(start = CoroutineStart.UNDISPATCHED) { repository.finish() }
        finishScreen.cancel()
        advanceUntilIdle()
        startJob.join()

        assertSame(background, observedInterceptor)
        assertTrue(repository.state.value.journeyOrNull?.phase is OngoingJourneyPhase.Verifying)

        // Fresh instance after restart loads the saved journey on first observation.
        holdCreate = false
        val afterRestart = createRepository(innerStore)
        val loaded = afterRestart.state.first { it !is OngoingJourneyState.Loading }
        assertTrue(loaded.journeyOrNull?.phase is OngoingJourneyPhase.Verifying)
    }

    @Test
    fun aLocationThatArrivesAfterFinishKeepsTheRideInThePath() = runTest {
        lateinit var world: OngoingJourneyWorld
        world = OngoingJourneyWorld(
            test = this,
            sightings = { tram.sightings(it..it) },
            // Never where the tram is, so that the path shows which of them it follows.
            player = { onTram(it).copy(north = 30.0) },
            onDiagnosticEvent = { if (it is DiagnosticEvent.JourneyFinished) world.reportLocation(Spot(0.0)) },
        )
        val beforeNextMatch = mutableListOf<OngoingJourney>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            world.repository.state.collect { state ->
                // The next match drops the ride, because the player never got off.
                state.journeyOrNull
                    ?.takeIf { it.phase is OngoingJourneyPhase.Verifying && it.rides.isNotEmpty() }
                    ?.let(beforeNextMatch::add)
            }
        }
        world.start()
        world.goTo(tram.leaves(3) + 21)
        world.finish()

        val onTheTram = tram.sightings(0..world.second).mapTo(hashSetOf()) { it.position }
        assertTrue(beforeNextMatch.isNotEmpty())
        beforeNextMatch.forEach { journey -> assertTrue(journey.path.any { it.position in onTheTram }) }
    }

    @Test
    fun checkingAgainWhileTheLastAnswerIsBeingSavedDoesNotEndTheJourneyTwice() = runTest {
        val canSave = CompletableDeferred<Unit>()
        val world = undecidedWorld(beforeSavingJourney = canSave::await)
        world.finish()
        val question = checkNotNull(world.journey).questions.single()
        val answering = launch {
            world.repository.answer(question.rideStartedAtEpochMillis, choiceOf(question.options.first().vehicle))
        }
        runCurrent()
        // The coordinator checks again as soon as the journey no longer waits for an answer.
        world.assertPhase<OngoingJourneyPhase.Verifying>()
        world.verifyAgain()
        canSave.complete(Unit)
        answering.join()
        runCurrent()

        val accepted = world.assertPhase<OngoingJourneyPhase.Ended.Accepted>()
        assertEquals(accepted.journeyId, world.journeys.savedJourneys.single().id)
        assertEquals(1, world.diagnostics.events.filterIsInstance<DiagnosticEvent.JourneyEnded>().size)
    }

    private suspend fun TestScope.undecidedWorld(
        isOnBoard: Boolean = false,
        stopCount: Int = 6,
        beforeSavingJourney: suspend () -> Unit = {},
    ): OngoingJourneyWorld {
        val local = TestVehicle(stopsEvery(spacing = 400, count = stopCount), route = "4", number = 1)
        val express = expressOf(local, startSecond = 60, route = "10", number = 2)
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { local.sightings(it..it) + express.withPositionsOf(local, it..it) },
            player = local.passenger(boarding = 0, exit = 4),
            beforeSavingJourney = beforeSavingJourney,
        )
        world.start()
        world.goTo(if (isOnBoard) local.leaves(3) + 10 else local.leaves(4) + 120)
        return world
    }

    private suspend fun TestScope.twoUndecidedRidesWorld(): OngoingJourneyWorld {
        val ride1Local = TestVehicle(stopsEvery(spacing = 400, count = 6), route = "4", number = 1)
        val ride1Express = expressOf(ride1Local, startSecond = 60, route = "10", number = 2)
        val ride2Start = ride1Local.arrivesAt(4) + 180
        val ride2Stops = stopsEvery(spacing = 400, count = 6, prefix = "B", north = 500.0)
        val ride2Local = TestVehicle(ride2Stops, startSecond = ride2Start, route = "6", number = 3)
        val ride2Express = expressOf(ride2Local, startSecond = ride2Start, route = "20", number = 4)
        val transferAt = ride1Local.arrivesAt(4) + 90
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { second ->
                ride1Local.sightings(second..second) +
                    ride1Express.withPositionsOf(ride1Local, second..second) +
                    ride2Local.sightings(second..second) +
                    ride2Express.withPositionsOf(ride2Local, second..second)
            },
            player = { second ->
                if (second < transferAt) {
                    ride1Local.passenger(boarding = 0, exit = 4)(second)
                } else {
                    ride2Local.passenger(boarding = 0, exit = 4)(second)
                }
            },
        )
        world.start()
        world.goTo(ride2Local.leaves(4) + 120)
        return world
    }

    private fun expressOf(local: TestVehicle, startSecond: Int, route: String, number: Int): TestVehicle = TestVehicle(
        stops = listOf(local.stops[0], TestStop("X-$number", local.stops[2].spot), local.stops[4]),
        startSecond = startSecond,
        metersPerSecond = 800.0 / (local.arrivesAt(2) - local.leaves(0)),
        route = route,
        number = number,
    )
}
