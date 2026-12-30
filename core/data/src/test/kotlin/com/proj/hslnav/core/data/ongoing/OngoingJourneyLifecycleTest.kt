package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.rides.TestStop
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.passenger
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.withPositionsOf
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourneyInfo
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OngoingJourneyLifecycleTest {
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
    private val onTram = tram.passenger(boarding = 1, exit = 4)

    @Test
    fun answerRecoversAskingAndAcceptsOfflineAfterProcessDeath() = runTest {
        val world = undecidedWorld()
        world.finish()
        assertEquals(OngoingJourneyPhase.ASKING, world.journey?.phase)
        val question = checkNotNull(world.journey).questions.single()
        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.killApp()
        world.isOnline = false
        world.openApp(isTracking = false)
        world.repository.answer(question.rideStartedAtEpochMillis, chosen?.id)

        assertEquals(OngoingJourneyPhase.ENDED, world.journey?.phase)
        assertEquals("10", world.journeys.savedJourneys.single().rides.single().vehicle?.routeName)
    }

    @Test
    fun answerAfterProcessDeathPast24HourHoldSettlesWithoutApplyingStaleChoice() = runTest {
        val world = undecidedWorld()
        world.finish()
        assertEquals(OngoingJourneyPhase.ASKING, world.journey?.phase)
        val question = checkNotNull(world.journey).questions.single()
        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle

        world.killApp()
        world.isOnline = false
        world.goTo(world.second + 24 * 3_600 + 60)
        world.openApp(isTracking = false)
        world.repository.answer(question.rideStartedAtEpochMillis, chosen?.id)

        assertEquals(OngoingJourneyPhase.ENDED, world.journey?.phase)
        assertNull(world.journeys.savedJourneys.single().rides.single().vehicle)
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
        assertEquals(OngoingJourneyPhase.TRACKING, loaded.journeyOrNull?.phase)
    }

    @Test
    fun commandsRunOnInjectedBackgroundDispatcherAndSurviveCallerCancellation() = runTest {
        val background = StandardTestDispatcher(testScheduler, name = "background")
        var observedInterceptor: ContinuationInterceptor? = null
        var holdCreate = true
        val innerStore = InMemoryOngoingJourneyStore()
        val store = object : OngoingJourneyStore by innerStore {
            override suspend fun create(info: StoredOngoingJourneyInfo) {
                observedInterceptor = currentCoroutineContext()[ContinuationInterceptor]
                if (holdCreate) delay(1_000)
                innerStore.create(info)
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
        fun createRepository(backingStore: OngoingJourneyStore): OngoingJourneyRepository {
            val session = OngoingJourneySession(OngoingJourneySaver(backingStore), background, backgroundScope)
            val verifier = OngoingJourneyVerifier(
                session,
                FakeJourneyRepository(),
                feed,
                clock,
                background,
                FakeDiagnostics(),
            )
            return DefaultOngoingJourneyRepository(
                session,
                verifier,
                FakeLocationRepository(),
                feed,
                clock,
                FakeDiagnostics(),
            )
        }

        val repository = createRepository(store)
        val startJob = launch(start = CoroutineStart.UNDISPATCHED) { repository.start() }
        val finishScreen = launch(start = CoroutineStart.UNDISPATCHED) { repository.finish() }
        finishScreen.cancel()
        advanceUntilIdle()
        startJob.join()

        assertSame(background, observedInterceptor)
        assertEquals(OngoingJourneyPhase.VERIFYING, repository.state.value.journeyOrNull?.phase)

        // Fresh instance after restart loads the saved journey on first observation.
        holdCreate = false
        val afterRestart = createRepository(innerStore)
        val loaded = afterRestart.state.first { it !is OngoingJourneyState.Loading }
        assertEquals(OngoingJourneyPhase.VERIFYING, loaded.journeyOrNull?.phase)
    }

    private suspend fun TestScope.undecidedWorld(): OngoingJourneyWorld {
        val local = TestVehicle(stopsEvery(spacing = 400, count = 6), route = "4")
        val express = TestVehicle(
            stops = listOf(local.stops[0], TestStop("X2", local.stops[2].spot), local.stops[4]),
            metersPerSecond = 800.0 / (local.arrivesAt(2) - local.leaves(0)),
            route = "10",
            number = 2,
        )
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { local.sightings(it..it) + express.withPositionsOf(local, it..it) },
            player = local.passenger(boarding = 0, exit = 4),
        )
        world.start()
        world.goTo(local.leaves(4) + 120)
        return world
    }
}
