package com.proj.hslnav.fakeride

import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.location.FakeLocationOverride
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FakeRideControllerTest {
    private val vehicles = FakeLiveVehicles()
    private val fakeLocation = FakeLocationOverride()
    private val messages = mutableListOf<String>()

    private val latitude get() = fakeLocation.fix.value?.position?.latitude

    @Test
    fun playerFollowsTheMatchingVehicleWithTheMostStopsLeft() = runTest {
        vehicles.nearby.value = connected(
            liveVehicle(number = 1, nextStop = 3),
            liveVehicle(number = 2, nextStop = 1),
            liveVehicle(number = 3, nextStop = 1, mode = TransitMode.BUS),
        )
        vehicles.followed.value = connected(liveVehicle(number = 2, latitude = 60.1, at = 1))

        controller().start(FakeRideRequest(mode = TransitMode.TRAM))
        runCurrent()
        assertEquals(LiveVehicleId(40, 2), vehicles.followedId)
        assertEquals(60.1, latitude)

        vehicles.followed.value = connected(liveVehicle(number = 2, latitude = 60.2, at = 2))
        advanceTimeBy(FIX_INTERVAL_MILLIS + 1)
        assertEquals(60.2, latitude)
        assertEquals(2L, fakeLocation.fix.value?.timestampMillis)
    }

    @Test
    fun searchWaitsForTheTripsOfTheOtherMatches() = runTest {
        val shortRide = liveVehicle(number = 1, nextStop = 3)
        vehicles.nearby.value = connected(shortRide, liveVehicle(number = 2, tripId = null))
        controller().start(FakeRideRequest())
        runCurrent()
        assertNull(vehicles.followedId)

        vehicles.nearby.value = connected(shortRide, liveVehicle(number = 2, nextStop = 1))
        runCurrent()

        assertEquals(LiveVehicleId(40, 2), vehicles.followedId)
    }

    @Test
    fun searchDoesNotWaitForeverForAMatchWithoutATrip() = runTest {
        vehicles.nearby.value = connected(liveVehicle(number = 1), liveVehicle(number = 2, tripId = null))
        controller().start(FakeRideRequest())
        advanceTimeBy(10_001)

        assertEquals(LiveVehicleId(40, 1), vehicles.followedId)
    }

    @Test
    fun playerStaysInPlaceDuringAndAfterASearchThatFindsNothing() = runTest {
        val controller = startedRide()
        vehicles.nearby.value = connected()

        controller.start(FakeRideRequest())
        advanceTimeBy(60_001)
        assertEquals("during the search", 60_000L, fakeLocation.fix.value?.timestampMillis)

        advanceTimeBy(120_000)
        assertTrue(messages.last().startsWith("Found no matching vehicle"))
        assertEquals("after the search", 180_000L, fakeLocation.fix.value?.timestampMillis)
        assertEquals(60.1, latitude)
    }

    @Test
    fun gettingOffKeepsThePlayerInPlaceWhileTheVehicleDrivesOn() = runTest {
        val controller = startedRide()

        controller.getOff()
        vehicles.followed.value = connected(liveVehicle(latitude = 60.9, at = 2))
        advanceTimeBy(3 * FIX_INTERVAL_MILLIS + 1)

        assertEquals(60.1, latitude)
        assertEquals("fixes stay fresh", 3 * FIX_INTERVAL_MILLIS, fakeLocation.fix.value?.timestampMillis)
    }

    @Test
    fun rideEndsWhenTheVehicleStartsAnotherTrip() = runTest {
        startedRide()

        vehicles.followed.value = connected(liveVehicle(latitude = 60.9, at = 2, tripId = "return trip"))
        advanceTimeBy(2 * FIX_INTERVAL_MILLIS)

        assertEquals(60.1, latitude)
        assertTrue(messages.last().startsWith("The trip ended"))
    }

    @Test
    fun rideEndsWhenTheVehicleGoesQuietAfterItsLastStop() = runTest {
        startedRide(nextStop = null)

        vehicles.followed.value = connected()
        advanceTimeBy(FIX_INTERVAL_MILLIS + 1)

        assertTrue(messages.last().startsWith("The trip ended"))
    }

    @Test
    fun rideContinuesAfterASignalGap() = runTest {
        startedRide()

        vehicles.followed.value = connected()
        advanceTimeBy(60_000)
        vehicles.followed.value = connected(liveVehicle(latitude = 60.2, at = 2))
        runCurrent()

        assertEquals(60.2, latitude)
    }

    @Test
    fun stoppingReturnsToTheRealLocation() = runTest {
        startedRide().stop()
        advanceTimeBy(2 * FIX_INTERVAL_MILLIS)

        assertNull(fakeLocation.fix.value)
    }

    @Test
    fun searchGivesUpWithoutTouchingTheLocation() = runTest {
        vehicles.nearby.value = connected(liveVehicle(tripId = null))

        controller().start(FakeRideRequest())
        advanceTimeBy(121_000)

        assertNull(fakeLocation.fix.value)
        assertTrue(messages.last().startsWith("Found no matching vehicle"))
    }

    @Test
    fun targetingVehicleIdObservesOnlyThatVehicleDirectly() = runTest {
        val targetId = LiveVehicleId(40, 999)
        vehicles.followed.value = connected(liveVehicle(number = 999, latitude = 60.25, at = 5))

        controller().start(FakeRideRequest(vehicleId = targetId))
        runCurrent()

        assertEquals(targetId, vehicles.followedId)
        assertEquals(0, vehicles.nearbySubscriptions)
        assertEquals(60.25, latitude)
    }

    @Test
    fun gettingOffWhenNotOnAVehicleLogsAndLeavesLocationCleared() = runTest {
        controller().getOff()
        runCurrent()

        assertNull(fakeLocation.fix.value)
        assertEquals(listOf("Not on a vehicle."), messages)
    }

    private fun TestScope.startedRide(nextStop: Int? = 1): FakeRideController {
        vehicles.nearby.value = connected(liveVehicle())
        vehicles.followed.value = connected(liveVehicle(latitude = 60.1, at = 1, nextStop = nextStop))
        return controller().also {
            it.start(FakeRideRequest())
            runCurrent()
        }
    }

    private fun TestScope.controller() = FakeRideController(
        liveVehicles = vehicles,
        fakeLocation = fakeLocation,
        scope = backgroundScope,
        clockMillis = { currentTime },
        log = messages::add,
    )

    private fun connected(vararg vehicles: LiveVehicle) = LiveVehicles(isConnected = true, vehicles.toList())
}

internal class FakeLiveVehicles : LiveVehicleRepository {
    val nearby = MutableStateFlow(LiveVehicles(isConnected = false, emptyList()))
    val followed = MutableStateFlow(LiveVehicles(isConnected = false, emptyList()))
    var followedId: LiveVehicleId? = null
        private set
    var nearbySubscriptions = 0
        private set

    override fun observeNearbyVehicles(
        playerPositions: Flow<GeoPoint>,
        followedVehicles: Flow<Set<LiveVehicleId>>,
    ): Flow<LiveVehicles> {
        nearbySubscriptions += 1
        return nearby
    }

    override fun observeVehicle(id: LiveVehicleId): Flow<LiveVehicles> = followed.also { followedId = id }
}

internal fun liveVehicle(
    number: Int = 446,
    mode: TransitMode = TransitMode.TRAM,
    latitude: Double = 60.17,
    at: Long = 0,
    nextStop: Int? = 1,
    tripId: String? = "trip",
) = LiveVehicle(
    id = LiveVehicleId(40, number),
    mode = mode,
    routeId = "HSL:1003",
    routeName = "3",
    directionId = 0,
    position = GeoPoint(latitude, 24.94),
    positionSource = VehiclePositionSource.GPS,
    positionAtEpochMillis = at,
    currentStopId = null,
    nextStopId = nextStop?.let { "HSL:$it" },
    trip = tripId?.let { id ->
        VehicleTrip(
            id = id,
            serviceDate = LocalDate.of(2026, 12, 23),
            stops = (1..3).map { stop ->
                VehicleTripStop(
                    TransitLocation(
                        id = "HSL:$stop",
                        name = "Stop $stop",
                        position = GeoPoint(60.17, 24.94),
                        kind = TransitLocationKind.STOP,
                        modes = setOf(mode),
                    ),
                    parentStation = null,
                )
            },
        )
    },
)
