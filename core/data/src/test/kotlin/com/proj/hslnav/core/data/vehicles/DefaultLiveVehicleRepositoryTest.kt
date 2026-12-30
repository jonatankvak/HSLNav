package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFilter
import com.proj.hslnav.core.network.vehicles.NetworkVehicleId
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which **Live Vehicles** a collector sees, and how it uses the feed. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLiveVehicleRepositoryTest : LiveVehicleRepositoryFixture() {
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
    fun singleVehicleUsesItsOwnFilter() = runTest {
        collect(repository().observeVehicle(LiveVehicleId(40, 446)))
        settle()

        assertEquals(listOf(NetworkVehicleFilter.Vehicle(NetworkVehicleId(40, 446))), feed.filters)
    }
}
