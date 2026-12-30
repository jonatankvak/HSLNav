package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.network.NetworkFailure
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How **Live Vehicles** get their **Vehicle Trips**. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveVehicleTripLookupTest : LiveVehicleRepositoryFixture() {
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
    fun eachFailedRequestIsLoggedOnceWithOnlyItsKind() = runTest {
        val gate = CompletableDeferred<Unit>()
        trips.gate = gate
        trips.failure = NetworkFailure.Http(404, retryAfterSeconds = null, IOException("private message"))
        collectNearby()
        feed.connect()
        repeat(3) { feed.report(position(vehicleNumber = it, departureSeconds = 80_000 + it)) }
        settle()

        gate.complete(Unit)
        settle()

        val failures = diagnostics.events.filterIsInstance<DiagnosticEvent.TripLookupFailed>()
        assertEquals(List(3) { DiagnosticEvent.TripLookupFailed("unavailable", "http_404") }, failures)
    }

    @Test
    fun theFoundTripThatWasNotUsedForTheLongestTimeIsForgottenFirst() = runTest {
        val repo = repository()
        playerPositions.emit(HELSINKI)
        val nearby = collect(repo.observeNearbyVehicles(playerPositions))
        feed.connect()
        reportVehicles(1..MAX_FOUND_TRIPS)
        settle()
        assertEquals(MAX_FOUND_TRIPS, trips.requests.size)
        nearby.cancel()
        runCurrent()

        val reusing = observeOne(repo, vehicleNumber = 1)
        assertEquals("trip-1", states.last().vehicles.single().trip?.id)
        assertEquals("all $MAX_FOUND_TRIPS trips are kept", MAX_FOUND_TRIPS, trips.requests.size)
        reusing.cancel()
        observeOne(repo, vehicleNumber = MAX_FOUND_TRIPS + 1).cancel()
        trips.requests.clear()

        observeOne(repo, vehicleNumber = 1).cancel()
        assertTrue("trip 1 was used again, so it is kept", trips.requests.isEmpty())
        observeOne(repo, vehicleNumber = 2).cancel()
        assertEquals(listOf(2), trips.requests.map { it.departureSeconds })
    }

    @Test
    fun aTripInUseIsNotForgottenWhenManyOthersPass() = runTest {
        val repo = repository()
        playerPositions.emit(HELSINKI)
        val nearby = collect(repo.observeNearbyVehicles(playerPositions))
        feed.connect()
        // At most two batches are nearby at once, so the trips in use always fit in the cache.
        val batches = 4
        val batchSize = MAX_FOUND_TRIPS / 3
        repeat(batches) { batch ->
            feed.report(position(vehicleNumber = 1, recordedAt = 1L + batch, departureSeconds = 1))
            settle()
            reportVehicles(List(batchSize) { 1_000 * (batch + 1) + it })
            advanceTimeBy(VEHICLE_STALE_AFTER_MILLIS / 2)
        }
        assertEquals(1 + batches * batchSize, trips.requests.size)
        nearby.cancel()
        runCurrent()
        trips.requests.clear()

        observeOne(repo, vehicleNumber = 1)

        assertEquals("trip-1", states.last().vehicles.single().trip?.id)
        assertTrue(trips.requests.isEmpty())
    }

    @Test
    fun laterFailuresDoNotHideAFoundTrip() = runTest {
        collectNearby()
        feed.connect()
        feed.report(position(vehicleNumber = 1))
        settle()

        listOf(
            NetworkFailure.Transport(IOException("offline")),
            NetworkFailure.Http(statusCode = 404, retryAfterSeconds = null, cause = IOException("missing")),
            NetworkFailure.Http(statusCode = 429, retryAfterSeconds = 60L, cause = IOException("limited")),
        ).forEachIndexed { index, failure ->
            trips.failure = failure
            feed.report(position(vehicleNumber = 1, recordedAt = 2L + index))
            feed.report(position(vehicleNumber = 10 + index, departureSeconds = 80_000 + index))
            settle()

            val tripIds = states.last().vehicles.associate { it.id.vehicleNumber to it.trip?.id }
            assertEquals("trip-76800", tripIds.getValue(1))
            assertNull(tripIds.getValue(10 + index))
        }
        assertEquals(1, trips.requests.count { it.departureSeconds == 76_800 })
    }

    @Test
    fun aTripFoundByAnotherCollectorReplacesAnEarlierFailure() = runTest {
        trips.failure = NetworkFailure.Transport(IOException("offline"))
        val repo = repository()
        playerPositions.emit(HELSINKI)
        collect(repo.observeNearbyVehicles(playerPositions))
        feed.connect()
        feed.report(position())
        settle()
        assertNull(states.last().vehicles.single().trip)

        trips.failure = null
        backgroundScope.launch { repo.observeVehicle(LiveVehicleId(40, 446)).collect {} }
        runCurrent()
        feed.connect()
        feed.report(position())
        settle()

        assertEquals("trip-76800", states.last().vehicles.single().trip?.id)
        assertEquals("the first collector does not wait for its own retry", 2, trips.requests.size)
    }

    @Test
    fun missingTripIsAskedAgainOnlyAfterTheGraceWindow() = runTest {
        trips.returnNull = true
        collectNearby()
        feed.connect()
        feed.report(position(recordedAt = 1))
        settle()
        feed.report(position(latitude = OUTSIDE_EXIT_RADIUS, recordedAt = 2))
        advanceTimeBy(TRIP_CACHE_GRACE_MILLIS / 2)

        feed.report(position(recordedAt = 3))
        settle()
        assertEquals("within the grace window", 1, trips.requests.size)

        feed.report(position(latitude = OUTSIDE_EXIT_RADIUS, recordedAt = 4))
        advanceTimeBy(TRIP_CACHE_GRACE_MILLIS + SETTLE_MILLIS)
        feed.report(position(recordedAt = 5))
        settle()
        assertEquals("after the grace window", 2, trips.requests.size)
    }

    @Test
    fun graceWindowStartsWhenALateLookupFinishes() = runTest {
        val gate = CompletableDeferred<Unit>()
        trips.gate = gate
        trips.returnNull = true
        collectNearby()
        feed.connect()
        feed.report(position(recordedAt = 1))
        settle()
        feed.report(position(latitude = OUTSIDE_EXIT_RADIUS, recordedAt = 2))
        advanceTimeBy(2 * TRIP_CACHE_GRACE_MILLIS)

        gate.complete(Unit)
        advanceTimeBy(TRIP_CACHE_GRACE_MILLIS / 2)
        feed.report(position(recordedAt = 3))
        settle()

        assertEquals(1, states.last().vehicles.size)
        assertEquals(1, trips.requests.size)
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
    fun http429CooldownRespectsFloorAndCap() = runTest {
        trips.failure = NetworkFailure.Http(429, retryAfterSeconds = 5L, IOException("short"))
        collectNearby()
        feed.connect()
        feed.report(position(recordedAt = 1))
        settle()
        trips.failure = null
        advanceTimeBy(15_000L)
        feed.report(position(recordedAt = 2))
        runCurrent()
        assertEquals("short Retry-After is raised to floor", 1, trips.requests.size)

        advanceTimeBy(TRIP_RETRY_DELAY_MILLIS)
        feed.report(position(recordedAt = 3))
        settle()
        assertEquals("trip-76800", states.last().vehicles.single().trip?.id)

        trips.failure = NetworkFailure.Http(429, retryAfterSeconds = 999L, IOException("long"))
        feed.report(position(vehicleNumber = 2, recordedAt = 4, departureSeconds = 80_000))
        settle()
        val afterLong429 = trips.requests.size
        trips.failure = null
        repeat(15) { step ->
            advanceTimeBy(20_000L)
            feed.report(position(vehicleNumber = 2, recordedAt = 5L + step, departureSeconds = 80_000))
        }
        settle()
        assertEquals(afterLong429 + 1, trips.requests.size)
        assertEquals("trip-80000", states.last().vehicles.single { it.id.vehicleNumber == 2 }.trip?.id)
    }

    @Test
    fun invalidTripResponseIsLoggedAsUnavailableWithoutRetry() = runTest {
        trips.failure = IllegalArgumentException("bad trip")
        collectNearby()
        feed.connect()
        repeat(3) {
            feed.report(position(recordedAt = 1L + it))
            advanceTimeBy(TRIP_RETRY_DELAY_MILLIS / 2)
        }

        assertEquals(1, trips.requests.size)
        assertEquals(
            listOf(DiagnosticEvent.TripLookupFailed("unavailable", "invalid_response")),
            diagnostics.events.filterIsInstance<DiagnosticEvent.TripLookupFailed>(),
        )
    }
}
