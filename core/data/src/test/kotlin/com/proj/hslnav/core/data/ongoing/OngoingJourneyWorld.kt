package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.toMillis
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent

/**
 * A player and vehicles that move in virtual time. Second 0 is when the test starts.
 *
 * @param sightings what the feed reports at a second.
 * @param player where the player is at a second, or null while the phone has no location.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class OngoingJourneyWorld(
    private val test: TestScope,
    private val sightings: (Int) -> List<LiveVehicle>,
    private val player: (Int) -> Spot?,
) {
    val store = InMemoryOngoingJourneyStore()
    val journeys = FakeJourneyRepository()
    val diagnostics = FakeDiagnostics()
    var isOnline = true
    lateinit var repository: DefaultOngoingJourneyRepository
        private set
    lateinit var tracker: OngoingJourneyTracker
        private set
    private lateinit var app: Job
    private val locations = FakeLocationRepository()

    private val second: Int get() = (test.currentTime / 1_000).toInt()
    val journey: OngoingJourney? get() = repository.state.value.journeyOrNull

    /** How far the player or the network moved the phone's clock. */
    var clockShiftMillis = 0L

    private val clock = object : DeviceClock() {
        override fun nowMillis(): Long = 0.toMillis() + test.currentTime + clockShiftMillis

        override fun elapsedMillis(): Long = test.currentTime
    }

    private val feed = object : LiveVehicleRepository {
        /** Reports every second, and notices a lost or restored connection at once. */
        override fun observeNearbyVehicles(
            playerPositions: Flow<GeoPoint>,
            followedVehicles: Flow<Set<LiveVehicleId>>,
        ): Flow<LiveVehicles> = channelFlow {
            playerPositions.first()
            while (true) {
                send(LiveVehicles(isOnline, if (isOnline) sightings(second) else emptyList()))
                delay(1_000)
            }
        }

        override fun observeVehicle(id: LiveVehicleId): Flow<LiveVehicles> = error("Not used")
    }

    init {
        openApp()
    }

    fun openApp(isTracking: Boolean = true) {
        val dispatcher = StandardTestDispatcher(test.testScheduler)
        val session = OngoingJourneySession(OngoingJourneySaver(store), dispatcher)
        val verifier =
            OngoingJourneyVerifier(session, journeys, feed, clock, dispatcher, diagnostics)
        repository = DefaultOngoingJourneyRepository(session, verifier, clock, diagnostics)
        tracker = OngoingJourneyTracker(session, verifier, locations, feed, clock, diagnostics)
        app = test.backgroundScope.launch {
            launch {
                while (true) {
                    player(second)?.let {
                        locations.setState(LocationState.Fix(it.toGeoPoint(), 10f, second.toMillis()))
                    }
                    delay(5_000)
                }
            }
            if (isTracking) tracker.run()
        }
        test.runCurrent()
    }

    suspend fun killApp() = app.cancelAndJoin()

    /** What the service or the job for returning internet does. */
    fun runAgain(): Job {
        val run = test.backgroundScope.launch { tracker.run() }
        test.runCurrent()
        return run
    }

    /** What the background work and the resumer do for a finished journey. */
    fun verifyAgain() {
        test.backgroundScope.launch { tracker.verify() }
        test.runCurrent()
    }

    /** What the background answer receiver does after process death. */
    fun refreshLocalQuestions() {
        test.backgroundScope.launch { tracker.refreshLocalQuestions() }
        test.runCurrent()
    }

    suspend fun start() {
        repository.start().getOrThrow()
        runAgain()
    }

    suspend fun finish() {
        repository.finish()
        test.runCurrent()
    }

    fun goTo(second: Int) {
        test.advanceTimeBy(second * 1_000L - test.currentTime)
        test.runCurrent()
    }
}
