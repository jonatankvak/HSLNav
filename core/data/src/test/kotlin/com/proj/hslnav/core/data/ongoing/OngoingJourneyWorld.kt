package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.toMillis
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.database.InMemoryDatabaseRule
import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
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
 * @param beforeSavingJourney can hold back the moment the accepted journey is saved.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class OngoingJourneyWorld(
    private val test: TestScope,
    private val sightings: (Int) -> List<LiveVehicle>,
    private val player: (Int) -> Spot?,
    private val onDiagnosticEvent: ((DiagnosticEvent) -> Unit)? = null,
    beforeSavingJourney: suspend () -> Unit = {},
) {
    val store = InMemoryOngoingJourneyStore()
    private val database = InMemoryDatabaseRule(Dispatchers.Unconfined)
    val journeys = AcceptedJourneys(database.journeys, beforeSavingJourney)
    val diagnostics = FakeDiagnostics()
    private val observedDiagnostics: Diagnostics = object : Diagnostics {
        override fun log(event: DiagnosticEvent) {
            diagnostics.log(event)
            onDiagnosticEvent?.invoke(event)
        }

        override fun report(failure: Throwable) = diagnostics.report(failure)
    }
    var isOnline = true
    lateinit var repository: OngoingJourneyRepository
        private set

    /** Everything that stops when the app is closed. */
    private lateinit var app: CoroutineScope
    private val locations = FakeLocationRepository()

    val second: Int get() = (test.currentTime / 1_000).toInt()
    val journey: OngoingJourney? get() = repository.state.value.journeyOrNull

    /** Fails in any other phase than [T]. */
    inline fun <reified T : OngoingJourneyPhase> assertPhase(): T {
        val phase = journey?.phase
        return phase as? T ?: throw AssertionError("Expected ${T::class.simpleName}, but was $phase")
    }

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
        test.backgroundScope.coroutineContext.job.invokeOnCompletion { database.close() }
        openApp()
    }

    fun openApp(isTracking: Boolean = true) {
        val dispatcher = StandardTestDispatcher(test.testScheduler)
        app = test.backgroundScope + SupervisorJob(test.backgroundScope.coroutineContext.job)
        repository = DefaultOngoingJourneyRepository(
            store,
            journeys,
            locations,
            feed,
            clock,
            observedDiagnostics,
            dispatcher,
            app,
        )
        app.launch {
            launch {
                while (true) {
                    player(second)?.let {
                        locations.setState(LocationState.Fix(it.toGeoPoint(), 10f, second.toMillis()))
                    }
                    delay(5_000)
                }
            }
            if (isTracking) repository.run()
        }
        test.runCurrent()
    }

    suspend fun killApp() = app.coroutineContext.job.cancelAndJoin()

    /** What the service or the job for returning internet does. */
    fun runAgain(): Job {
        val run = app.launch { repository.run() }
        test.runCurrent()
        return run
    }

    /** What the background work and the resumer do for a finished journey. */
    fun verifyAgain() {
        app.launch { repository.verify() }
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

    /** Between the regular ones. Nothing has handled it yet when this returns. */
    fun reportLocation(spot: Spot) = locations.setState(LocationState.Fix(spot.toGeoPoint(), 10f, second.toMillis()))

    fun goTo(second: Int) {
        test.advanceTimeBy(second * 1_000L - test.currentTime)
        test.runCurrent()
    }
}

/** The real store. Saving in it can be held back or fail. */
internal class AcceptedJourneys(
    private val store: JourneyDurableStore,
    private val beforeSaving: suspend () -> Unit,
) : JourneyDurableStore by store {
    var saveFailure: Exception? = null
    val savedJourneys: List<Journey> get() = runBlocking { store.getJourneys() }

    override suspend fun saveAcceptedJourney(journey: Journey) {
        beforeSaving()
        saveFailure?.let { throw it }
        store.saveAcceptedJourney(journey)
    }
}

/** Only this vehicle, although the button can have more behind it. */
internal fun choiceOf(vehicle: RideVehicle?) = VehicleChoice.Vehicles(listOf(checkNotNull(vehicle).id))
