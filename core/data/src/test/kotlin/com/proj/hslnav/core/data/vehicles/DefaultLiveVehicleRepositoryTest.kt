package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.data.FakeClock
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.vehicles.LiveVehicleRemoteSource
import com.proj.hslnav.core.network.vehicles.NetworkPositionSource
import com.proj.hslnav.core.network.vehicles.NetworkTripKey
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFeedEvent
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFilter
import com.proj.hslnav.core.network.vehicles.NetworkVehicleId
import com.proj.hslnav.core.network.vehicles.NetworkVehiclePosition
import com.proj.hslnav.core.network.vehicles.NetworkVehicleTrip
import com.proj.hslnav.core.network.vehicles.NetworkVehicleTripStop
import com.proj.hslnav.core.network.vehicles.VehicleTripRemoteSource
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLiveVehicleRepositoryTest {
    private val feed = FakeLiveVehicleRemoteSource()
    private val trips = FakeVehicleTripRemoteSource()
    private val playerPositions = MutableSharedFlow<GeoPoint>(replay = 1)
    private val states = mutableListOf<LiveVehicles>()
    private val recorder = EventRecorder()

    @Test
    fun nearbyVehiclesCarryTheirTripAndOrderedStops() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position())
        settle()

        val vehicle = states.last().vehicles.single()
        assertTrue(states.last().isConnected)
        assertEquals(LiveVehicleId(40, 446), vehicle.id)
        assertEquals(TransitMode.TRAM, vehicle.mode)
        assertEquals("HSL:1003", vehicle.routeId)
        assertEquals(1, vehicle.directionId)
        assertEquals(LocalDate.of(2026, 12, 23), vehicle.trip?.serviceDate)
        assertEquals(listOf("HSL:1", "HSL:2", "HSL:3"), vehicle.trip?.stops?.map { it.location.id })
    }

    @Test
    fun feedOpensWithTheFirstPlayerPositionAndClosesWithTheCollector() = runTest {
        val collection = collect(repository().observeNearbyVehicles(playerPositions))
        settle()
        assertEquals(0, feed.openConnections)
        assertEquals(listOf(LiveVehicles(isConnected = false, vehicles = emptyList())), states)

        playerPositions.emit(HELSINKI)
        settle()
        assertEquals(1, feed.openConnections)

        collection.cancel()
        runCurrent()
        assertEquals(0, feed.openConnections)
    }

    @Test
    fun movingPlayerUpdatesTheFilterOnTheSameConnection() = runTest {
        collectNearby()

        playerPositions.emit(GeoPoint(60.20, 24.95))
        settle()

        assertEquals(1, feed.connectionCount)
        assertEquals(listOf(60.17, 60.20), feed.filters.map { (it as NetworkVehicleFilter.Around).latitude })
    }

    @Test
    fun followedVehiclesAreKeptWhereverTheyAreOnTheSameConnection() = runTest {
        val followed = MutableStateFlow(emptySet<LiveVehicleId>())
        playerPositions.emit(HELSINKI)
        collect(repository().observeNearbyVehicles(playerPositions, followed))
        feed.connect()
        followed.value = setOf(LiveVehicleId(40, 446))
        settle()

        feed.report(position(latitude = 60.25))
        feed.report(position(vehicleNumber = 1, latitude = 60.25))
        feed.report(position(vehicleNumber = 2))
        settle()

        assertEquals(1, feed.connectionCount)
        assertEquals(setOf(446, 2), states.last().vehicles.map { it.id.vehicleNumber }.toSet())
    }

    @Test
    fun lostConnectionIsReportedAndRetriedFromTheLatestPosition() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position())
        settle()

        feed.lose()
        settle()
        assertFalse(states.last().isConnected)
        assertEquals("last known vehicles stay", 1, states.last().vehicles.size)

        playerPositions.emit(GeoPoint(60.20, 24.95))
        advanceTimeBy(RECONNECT_DELAY_MILLIS - 2 * SETTLE_MILLIS)
        assertEquals("no early retry", 1, feed.connectionCount)

        advanceTimeBy(2 * SETTLE_MILLIS)
        feed.connect()
        feed.report(position(latitude = 60.20, longitude = 24.95, recordedAt = 2))
        settle()
        assertEquals(2, feed.connectionCount)
        assertEquals(60.20, (feed.filters.last() as NetworkVehicleFilter.Around).latitude, 0.0)
        assertTrue(states.last().isConnected)
        assertEquals(1, states.last().vehicles.size)
    }

    @Test
    fun retriesContinueWhileTheFeedStaysDown() = runTest {
        collectNearby()

        repeat(3) {
            feed.lose()
            advanceTimeBy(RECONNECT_DELAY_MILLIS + SETTLE_MILLIS)
        }

        assertEquals(4, feed.connectionCount)
    }

    @Test
    fun repeatedAndOutOfOrderPositionsAreIgnored() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position(latitude = 60.172, recordedAt = 5))
        feed.report(position(latitude = 60.170, recordedAt = 4))
        feed.report(position(latitude = 60.171, recordedAt = 5))
        settle()

        assertEquals(60.172, states.last().vehicles.single().position.latitude, 0.0)
    }

    @Test
    fun farVehiclesInSameGeohashCellAreIgnoredWithoutTripLookups() = runTest {
        collectNearby()
        feed.connect()
        // Same 0.01° cell as (60.17, 24.94) (~890 m north), outside 300 m + 100 m tracking margin.
        feed.report(position(vehicleNumber = 1, latitude = 60.178, departureSeconds = 70_000))
        // ~333 m north, inside the 400 m tracking radius.
        feed.report(position(vehicleNumber = 2, latitude = 60.173, departureSeconds = 71_000))
        settle()

        assertEquals(listOf(LiveVehicleId(40, 2)), states.last().vehicles.map { it.id })
        assertEquals(listOf(71_000), trips.requests.map { it.departureSeconds })
    }

    @Test
    fun movingAwayPrunesPreviouslyTrackedFarVehicles() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position(vehicleNumber = 1, latitude = 60.17))
        settle()
        assertEquals(1, states.last().vehicles.size)

        playerPositions.emit(GeoPoint(60.20, 24.95))
        settle()

        assertTrue(states.last().vehicles.isEmpty())
    }

    @Test
    fun vehicleOscillatingAcrossAdmitBoundaryDoesNotTriggerDuplicateLookups() = runTest {
        collectNearby()
        feed.connect()
        // ~390 m north (inside 400 m admit radius) vs ~420 m north (inside 600 m exit radius).
        val insideAdmit = 60.1735
        val betweenAdmitAndExit = 60.1738
        feed.report(position(vehicleNumber = 1, latitude = insideAdmit, recordedAt = 1))
        settle()
        assertEquals(1, trips.requests.size)

        repeat(6) { step ->
            val lat = if (step % 2 == 0) betweenAdmitAndExit else insideAdmit
            feed.report(position(vehicleNumber = 1, latitude = lat, recordedAt = 2L + step))
            advanceTimeBy(10_000L)
            runCurrent()
        }

        assertEquals(1, trips.requests.size)
        assertEquals("trip-76800", states.last().vehicles.single().trip?.id)
    }

    @Test
    fun vehicleLeavingExitRadiusAndReturningWithinGraceReusesCachedTrip() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position(vehicleNumber = 1, latitude = 60.17, recordedAt = 1))
        settle()
        assertEquals(1, trips.requests.size)

        // ~700 m north, outside the 600 m exit radius.
        feed.report(position(vehicleNumber = 1, latitude = 60.1763, recordedAt = 2))
        settle()
        assertTrue(states.last().vehicles.isEmpty())

        // Returns within the 30s grace window: reuses the cached trip without another API call.
        feed.report(position(vehicleNumber = 1, latitude = 60.17, recordedAt = 3))
        settle()
        assertEquals(1, trips.requests.size)
        assertEquals("trip-76800", states.last().vehicles.single().trip?.id)
    }

    @Test
    fun vehicleReturningMuchLaterReusesTheFoundTrip() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position(vehicleNumber = 1, recordedAt = 1))
        settle()
        assertEquals(1, trips.requests.size)

        advanceTimeBy(VEHICLE_STALE_AFTER_MILLIS + 2 * TRIP_CACHE_GRACE_MILLIS)
        settle()
        assertTrue(states.last().vehicles.isEmpty())

        feed.report(position(vehicleNumber = 1, recordedAt = 2))
        settle()
        assertEquals(1, trips.requests.size)
        assertEquals("trip-76800", states.last().vehicles.single().trip?.id)
    }

    @Test
    fun anotherCollectorReusesTheFoundTrip() = runTest {
        val repo = repository()
        playerPositions.emit(HELSINKI)
        val nearby = collect(repo.observeNearbyVehicles(playerPositions))
        settle()
        feed.connect()
        feed.report(position())
        settle()
        nearby.cancel()
        runCurrent()

        val laterStates = mutableListOf<LiveVehicles>()
        backgroundScope.launch { repo.observeVehicle(LiveVehicleId(40, 446)).collect(laterStates::add) }
        runCurrent()
        feed.connect()
        feed.report(position(recordedAt = 2))
        settle()

        assertEquals("trip-76800", laterStates.last().vehicles.single().trip?.id)
        assertEquals(1, trips.requests.size)
    }

    @Test
    fun foundTripsAreShownDuringARateLimit() = runTest {
        val repo = repository()
        playerPositions.emit(HELSINKI)
        val nearby = collect(repo.observeNearbyVehicles(playerPositions))
        settle()
        feed.connect()
        feed.report(position())
        settle()
        trips.failure = NetworkFailure.Http(statusCode = 429, retryAfterSeconds = 60L, cause = IOException("limited"))
        feed.report(position(vehicleNumber = 2, departureSeconds = 80_000))
        settle()
        assertEquals(2, trips.requests.size)
        nearby.cancel()
        runCurrent()

        val laterStates = mutableListOf<LiveVehicles>()
        backgroundScope.launch { repo.observeVehicle(LiveVehicleId(40, 446)).collect(laterStates::add) }
        runCurrent()
        feed.connect()
        feed.report(position(recordedAt = 2))
        settle()

        assertEquals("trip-76800", laterStates.last().vehicles.single().trip?.id)
        assertEquals(2, trips.requests.size)
    }

    @Test
    fun foundTripsDoNotWaitForSlowRequests() = runTest {
        val repo = repository()
        playerPositions.emit(HELSINKI)
        collect(repo.observeNearbyVehicles(playerPositions))
        settle()
        feed.connect()
        feed.report(position(vehicleNumber = 1))
        settle()
        advanceTimeBy(VEHICLE_STALE_AFTER_MILLIS + 2 * TRIP_CACHE_GRACE_MILLIS)
        trips.gate = CompletableDeferred()
        repeat(MAX_PARALLEL_TRIP_LOOKUPS) {
            feed.report(position(vehicleNumber = 10 + it, departureSeconds = 80_000 + it))
        }
        settle()

        feed.report(position(vehicleNumber = 1, recordedAt = 2))
        settle()

        val returned = states.last().vehicles.single { it.id == LiveVehicleId(40, 1) }
        assertEquals("trip-76800", returned.trip?.id)
    }

    @Test
    fun twoCollectorsAskForTheSameTripOnlyOnce() = runTest {
        val gate = CompletableDeferred<Unit>()
        trips.gate = gate
        val repo = repository()
        playerPositions.emit(HELSINKI)
        collect(repo.observeNearbyVehicles(playerPositions))
        feed.connect()
        feed.report(position())
        settle()
        val otherStates = mutableListOf<LiveVehicles>()
        backgroundScope.launch { repo.observeVehicle(LiveVehicleId(40, 446)).collect(otherStates::add) }
        runCurrent()
        feed.connect()
        feed.report(position())
        settle()

        gate.complete(Unit)
        settle()

        assertEquals(1, trips.requests.size)
        assertEquals("trip-76800", states.last().vehicles.single().trip?.id)
        assertEquals("trip-76800", otherStates.last().vehicles.single().trip?.id)
        val outcomes = recorder.events.filterIsInstance<FieldRecordingEvent.TripLookup>().map { it.outcome }
        assertEquals(listOf("found", "reused"), outcomes.sorted())
    }

    @Test
    fun whenOneCollectorStopsTheOtherAsksForTheTripItself() = runTest {
        trips.gate = CompletableDeferred()
        val repo = repository()
        playerPositions.emit(HELSINKI)
        val first = collect(repo.observeNearbyVehicles(playerPositions))
        feed.connect()
        feed.report(position())
        settle()
        val otherStates = mutableListOf<LiveVehicles>()
        backgroundScope.launch { repo.observeVehicle(LiveVehicleId(40, 446)).collect(otherStates::add) }
        runCurrent()
        feed.connect()
        feed.report(position())
        settle()

        trips.gate = null
        first.cancel()
        settle()

        assertEquals("trip-76800", otherStates.last().vehicles.single().trip?.id)
    }

    @Test
    fun recordingsTellReusedTripsFromRequests() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position(vehicleNumber = 1))
        settle()
        advanceTimeBy(VEHICLE_STALE_AFTER_MILLIS + 2 * TRIP_CACHE_GRACE_MILLIS)
        feed.report(position(vehicleNumber = 1, recordedAt = 2))
        settle()

        val lookups = recorder.events.filterIsInstance<FieldRecordingEvent.TripLookup>()
        assertEquals(listOf("found", "reused"), lookups.map { it.outcome })
        assertTrue("a replay needs the stops", lookups.all { it.stops.orEmpty().isNotEmpty() })
        assertTrue("recordings use the time of day", lookups.all { it.ts == STARTED_AT })
    }

    @Test
    fun eachRequestIsRecordedOnceWhenSeveralEndTogether() = runTest {
        val gate = CompletableDeferred<Unit>()
        trips.gate = gate
        collectNearby()
        feed.connect()
        repeat(3) { feed.report(position(vehicleNumber = it, departureSeconds = 80_000 + it)) }
        settle()

        gate.complete(Unit)
        settle()

        val lookups = recorder.events.filterIsInstance<FieldRecordingEvent.TripLookup>()
        assertEquals(3, trips.requests.size)
        assertEquals(listOf("found", "found", "found"), lookups.map { it.outcome })
        assertEquals(3, lookups.distinctBy { it.startTime }.size)
    }

    @Test
    fun aTripInUseIsNotForgottenWhenManyOthersPass() {
        val cache = FoundTripCache(maxSize = 2)
        val tracker = LiveVehicleTracker()
        val ridden = position()
        fun trip(id: String) = VehicleTrip(id, LocalDate.of(2026, 12, 23), stops = emptyList())
        cache[ridden.tripKey] = trip("ridden")
        tracker.onPosition(ridden, nowMillis = 0L)

        repeat(5) { index ->
            tracker.useKnownTrips(nowMillis = index * 1_000L, cache::get)
            cache[ridden.tripKey.copy(departureSeconds = index)] = trip("other-$index")
        }

        assertEquals("ridden", cache[ridden.tripKey]?.id)
    }

    @Test
    fun lateFailureOrUnavailableDoesNotOverwriteAlreadyFoundTrip() {
        val tracker = LiveVehicleTracker()
        val vehiclePosition = position(vehicleNumber = 1, latitude = 60.17, recordedAt = 1)
        val foundTrip = VehicleTrip(
            id = "trip-found",
            serviceDate = LocalDate.of(2026, 12, 23),
            stops = emptyList(),
        )
        tracker.onPosition(vehiclePosition, nowMillis = 1_000L)
        tracker.onTripLookup(vehiclePosition.tripKey, TripLookup.Found(foundTrip), nowMillis = 1_000L)

        tracker.onTripLookup(vehiclePosition.tripKey, TripLookup.Failed(retryAtMillis = 31_000L), nowMillis = 2_000L)
        tracker.onTripLookup(
            vehiclePosition.tripKey,
            TripLookup.RateLimited(retryAtMillis = 62_000L),
            nowMillis = 2_000L,
        )
        tracker.onTripLookup(vehiclePosition.tripKey, TripLookup.Unavailable(), nowMillis = 3_000L)

        assertEquals(foundTrip, tracker.snapshot().vehicles.single().trip)
    }

    @Test
    fun secondCollectorRespectsShared429CooldownTriggeredByFirstCollector() = runTest {
        val repo = repository()
        trips.failure = NetworkFailure.Http(
            statusCode = 429,
            retryAfterSeconds = 60L,
            cause = IOException("limited"),
        )
        playerPositions.emit(HELSINKI)
        val firstCollector = collect(repo.observeNearbyVehicles(playerPositions))
        settle()
        feed.connect()
        feed.report(position(vehicleNumber = 1, departureSeconds = 70_000))
        settle()
        assertEquals(1, trips.requests.size)

        // Switch from nearby observation to a single-vehicle collector while 60s cooldown is active.
        firstCollector.cancel()
        runCurrent()
        trips.failure = null

        val secondStates = mutableListOf<LiveVehicles>()
        backgroundScope.launch {
            repo.observeVehicle(LiveVehicleId(40, 2)).collect(secondStates::add)
        }
        runCurrent()
        feed.connect()
        feed.report(position(vehicleNumber = 2, departureSeconds = 71_000))
        advanceTimeBy(25_000L)
        feed.report(position(vehicleNumber = 2, recordedAt = 2, departureSeconds = 71_000))
        advanceTimeBy(25_000L)
        feed.report(position(vehicleNumber = 2, recordedAt = 3, departureSeconds = 71_000))
        runCurrent()

        assertEquals("second collector must honor shared 429 cooldown", 1, trips.requests.size)
        assertNull(secondStates.last().vehicles.single().trip)

        advanceTimeBy(15_000L)
        settle()
        assertEquals(2, trips.requests.size)
        assertEquals("trip-71000", secondStates.last().vehicles.single().trip?.id)
    }

    @Test
    fun silentVehicleIsRemoved() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position())
        settle()

        advanceTimeBy(VEHICLE_STALE_AFTER_MILLIS)
        runCurrent()

        assertEquals(LiveVehicles(isConnected = true, vehicles = emptyList()), states.last())
    }

    @Test
    fun eachTripIsLookedUpOnceEvenWhenVehiclesShareIt() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position(vehicleNumber = 1))
        feed.report(position(vehicleNumber = 2))
        settle()
        feed.report(position(vehicleNumber = 1, recordedAt = 2))
        settle()

        assertEquals(1, trips.requests.size)
        assertTrue(states.last().vehicles.all { it.trip != null })
    }

    @Test
    fun vehicleStartingAnotherTripGetsTheNewOne() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position())
        settle()

        feed.report(position(recordedAt = 2, departureSeconds = 80_000))
        settle()

        assertEquals("trip-80000", states.last().vehicles.single().trip?.id)
    }

    @Test
    fun failedTripLookupIsRetriedLater() = runTest {
        trips.failure = NetworkFailure.Transport(IOException("offline"))
        collectNearby()
        feed.connect()
        feed.report(position())
        settle()
        assertNull(states.last().vehicles.single().trip)

        trips.failure = null
        advanceTimeBy(TRIP_RETRY_DELAY_MILLIS / 2)
        feed.report(position(recordedAt = 2))
        settle()
        assertEquals("no early retry", 1, trips.requests.size)

        advanceTimeBy(TRIP_RETRY_DELAY_MILLIS / 2)
        settle()
        assertEquals("trip-76800", states.last().vehicles.single().trip?.id)
    }

    @Test
    fun http429AppliesSharedRetryAfterCooldownAcrossQueuedLookups() = runTest {
        trips.failure = NetworkFailure.Http(statusCode = 429, retryAfterSeconds = 60L, cause = IOException("limited"))
        collectNearby()
        feed.connect()
        // Report more vehicles than MAX_PARALLEL_TRIP_LOOKUPS to verify queued lookups pause too.
        repeat(6) { index ->
            feed.report(position(vehicleNumber = index + 1, departureSeconds = 70_000 + index))
        }
        settle()

        val initialRequests = trips.requests.size
        assertTrue(
            "at most MAX_PARALLEL_TRIP_LOOKUPS hit before cooldown",
            initialRequests <= MAX_PARALLEL_TRIP_LOOKUPS,
        )

        trips.failure = null
        // Refresh vehicle timestamps halfway through the 60s Retry-After window so they do not go stale.
        advanceTimeBy(25_000L)
        repeat(6) { index ->
            feed.report(position(vehicleNumber = index + 1, recordedAt = 2, departureSeconds = 70_000 + index))
        }
        advanceTimeBy(25_000L)
        repeat(6) { index ->
            feed.report(position(vehicleNumber = index + 1, recordedAt = 3, departureSeconds = 70_000 + index))
        }
        runCurrent()
        assertEquals("no lookups during 60s Retry-After cooldown", initialRequests, trips.requests.size)

        advanceTimeBy(15_000L)
        settle()
        assertTrue(states.last().vehicles.all { it.trip != null })
    }

    @Test
    fun nonRetryableClientHttpErrorIsNotRetried() = runTest {
        trips.failure = NetworkFailure.Http(
            statusCode = 403,
            retryAfterSeconds = null,
            cause = IOException("forbidden"),
        )
        collectNearby()
        feed.connect()
        repeat(4) {
            feed.report(position(recordedAt = 1L + it))
            advanceTimeBy(TRIP_RETRY_DELAY_MILLIS / 2)
        }

        assertEquals(1, trips.requests.size)
        assertNull(states.last().vehicles.single().trip)
    }

    @Test
    fun missingTripIsUnavailableAndNotRetried() = runTest {
        trips.returnNull = true
        collectNearby()
        feed.connect()
        repeat(4) {
            feed.report(position(recordedAt = 1L + it))
            advanceTimeBy(TRIP_RETRY_DELAY_MILLIS / 2)
        }

        assertEquals(1, trips.requests.size)
        assertNull(states.last().vehicles.single().trip)
    }

    @Test
    fun invalidServiceDateDoesNotCrashOrQueryTripSource() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position(vehicleNumber = 1, serviceDate = "not-a-date", departureSeconds = 70_000))
        feed.report(position(vehicleNumber = 2, serviceDate = "2026-12-23", departureSeconds = 71_000))
        settle()

        assertEquals(listOf(71_000), trips.requests.map { it.departureSeconds })
        val byId = states.last().vehicles.associateBy { it.id.vehicleNumber }
        assertNull(byId.getValue(1).trip)
        assertEquals("trip-71000", byId.getValue(2).trip?.id)
    }

    @Test
    fun parallelTripLookupsRespectConcurrencyCap() = runTest {
        val gate = CompletableDeferred<Unit>()
        trips.gate = gate
        collectNearby()
        feed.connect()
        repeat(10) { index ->
            feed.report(position(vehicleNumber = index + 1, departureSeconds = 70_000 + index))
        }
        advanceTimeBy(SNAPSHOT_INTERVAL_MILLIS)
        runCurrent()

        assertEquals(MAX_PARALLEL_TRIP_LOOKUPS, trips.inFlight)
        assertEquals(MAX_PARALLEL_TRIP_LOOKUPS, trips.maxObservedInFlight)

        gate.complete(Unit)
        settle()

        assertEquals(MAX_PARALLEL_TRIP_LOOKUPS, trips.maxObservedInFlight)
        assertEquals(10, trips.requests.size)
        assertTrue(states.last().vehicles.all { it.trip != null })
    }

    @Test
    fun missingApiKeyKeepsVehiclesWithoutRetryingTheirTrips() = runTest {
        trips.failure = NetworkFailure.Configuration()
        collectNearby()
        feed.connect()
        repeat(5) {
            feed.report(position(recordedAt = 1L + it))
            advanceTimeBy(TRIP_RETRY_DELAY_MILLIS / 2)
        }

        assertEquals(1, trips.requests.size)
        assertNull(states.last().vehicles.single().trip)
    }

    @Test
    fun singleVehicleUsesItsOwnFilter() = runTest {
        collect(repository().observeVehicle(LiveVehicleId(40, 446)))
        settle()

        assertEquals(listOf(NetworkVehicleFilter.Vehicle(NetworkVehicleId(40, 446))), feed.filters)
    }

    private fun TestScope.repository() = DefaultLiveVehicleRepository(
        vehicleSource = feed,
        tripSource = trips,
        clock = FakeClock(elapsed = { currentTime }, now = { STARTED_AT }),
        dispatcher = StandardTestDispatcher(testScheduler),
        fieldRecorder = recorder,
    )

    private suspend fun TestScope.collectNearby() {
        playerPositions.emit(HELSINKI)
        collect(repository().observeNearbyVehicles(playerPositions))
        settle()
    }

    private fun TestScope.collect(flow: Flow<LiveVehicles>): Job =
        backgroundScope.launch { flow.collect(states::add) }.also { runCurrent() }

    /** Two snapshots: one starts the trip lookups and the next one shows them. */
    private fun TestScope.settle() {
        advanceTimeBy(SETTLE_MILLIS)
        runCurrent()
    }

    private fun position(
        vehicleNumber: Int = 446,
        latitude: Double = 60.17,
        longitude: Double = 24.94,
        recordedAt: Long = 1,
        serviceDate: String = "2026-12-23",
        departureSeconds: Int = 76_800,
    ) = NetworkVehiclePosition(
        vehicleId = NetworkVehicleId(40, vehicleNumber),
        mode = NetworkTransitMode.TRAM,
        routeName = "3",
        tripKey = NetworkTripKey("HSL:1003", 1, serviceDate, departureSeconds),
        latitude = latitude,
        longitude = longitude,
        source = NetworkPositionSource.GPS,
        recordedAtEpochMillis = recordedAt,
        currentStopId = null,
        nextStopId = "HSL:2",
    )

    private companion object {
        const val SETTLE_MILLIS = 2 * SNAPSHOT_INTERVAL_MILLIS

        /** 27 December 2026. */
        const val STARTED_AT = 1_798_329_600_000L
        val HELSINKI = GeoPoint(60.17, 24.94)
    }
}

private class FakeLiveVehicleRemoteSource : LiveVehicleRemoteSource {
    private var events = Channel<NetworkVehicleFeedEvent>(Channel.UNLIMITED)
    val filters = mutableListOf<NetworkVehicleFilter>()
    var connectionCount = 0
        private set
    var openConnections = 0
        private set

    override fun observeVehicles(filters: Flow<NetworkVehicleFilter>): Flow<NetworkVehicleFeedEvent> = channelFlow {
        connectionCount += 1
        openConnections += 1
        events = Channel(Channel.UNLIMITED)
        coroutineScope {
            launch { filters.collect(this@FakeLiveVehicleRemoteSource.filters::add) }
            for (event in events) send(event)
        }
    }.onCompletion { openConnections -= 1 }

    fun connect() {
        events.trySend(NetworkVehicleFeedEvent.Connected)
    }

    fun report(position: NetworkVehiclePosition) {
        events.trySend(NetworkVehicleFeedEvent.PositionReceived(position))
    }

    fun lose() {
        events.close(NetworkFailure.Transport(IOException("connection lost")))
    }
}

private class FakeVehicleTripRemoteSource : VehicleTripRemoteSource {
    val requests = mutableListOf<NetworkTripKey>()
    var failure: NetworkFailure? = null
    var returnNull = false
    var gate: CompletableDeferred<Unit>? = null
    var inFlight = 0
        private set
    var maxObservedInFlight = 0
        private set

    override suspend fun findTrip(key: NetworkTripKey): NetworkVehicleTrip? {
        requests += key
        inFlight += 1
        maxObservedInFlight = maxOf(maxObservedInFlight, inFlight)
        try {
            gate?.await()
            failure?.let { throw it }
            if (returnNull) return null
            return NetworkVehicleTrip(
                id = "trip-${key.departureSeconds}",
                stops = listOf("HSL:1", "HSL:2", "HSL:3").map { id ->
                    NetworkVehicleTripStop(
                        location = NetworkTransitLocation(
                            id = id,
                            name = "Stop $id",
                            latitude = 60.17,
                            longitude = 24.94,
                            kind = NetworkTransitLocationKind.STOP,
                            modes = setOf(NetworkTransitMode.TRAM),
                        ),
                        parentStation = null,
                    )
                },
            )
        } finally {
            inFlight -= 1
        }
    }
}

private class EventRecorder : FieldRecorder by NoOpFieldRecorder {
    val events = mutableListOf<FieldRecordingEvent>()

    override fun record(event: FieldRecordingEvent, flushImmediately: Boolean) {
        events += event
    }
}
