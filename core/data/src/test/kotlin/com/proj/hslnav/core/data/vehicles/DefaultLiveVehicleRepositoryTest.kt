package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.TransitMode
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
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
        feed.report(position(recordedAt = 2))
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
        feed.report(position(latitude = 60.18, recordedAt = 5))
        feed.report(position(latitude = 60.11, recordedAt = 4))
        feed.report(position(latitude = 60.12, recordedAt = 5))
        settle()

        assertEquals(60.18, states.last().vehicles.single().position.latitude, 0.0)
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

    private fun TestScope.repository() = DefaultLiveVehicleRepository(feed, trips, clockMillis = { currentTime })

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
        recordedAt: Long = 1,
        departureSeconds: Int = 76_800,
    ) = NetworkVehiclePosition(
        vehicleId = NetworkVehicleId(40, vehicleNumber),
        mode = NetworkTransitMode.TRAM,
        routeName = "3",
        tripKey = NetworkTripKey("HSL:1003", 1, "2026-12-23", departureSeconds),
        latitude = latitude,
        longitude = 24.94,
        source = NetworkPositionSource.GPS,
        recordedAtEpochMillis = recordedAt,
        currentStopId = null,
        nextStopId = "HSL:2",
    )

    private companion object {
        const val SETTLE_MILLIS = 2 * SNAPSHOT_INTERVAL_MILLIS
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

    override suspend fun findTrip(key: NetworkTripKey): NetworkVehicleTrip {
        requests += key
        failure?.let { throw it }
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
    }
}
