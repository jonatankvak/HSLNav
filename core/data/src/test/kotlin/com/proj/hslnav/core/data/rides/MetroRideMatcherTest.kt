package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MetroRideMatcherTest {
    private val matcher = RideMatcher(acceptsFakeLocations = false)
    private val line = stopsEvery(spacing = 1_200, count = 6, prefix = "M")
    private val train = metro(startSecond = 100, number = 1)
    private val end = 1_200

    /** The entrance is some way from the platform. */
    private fun entrance(station: Int) = line[station].spot.copy(north = 150.0)

    private fun metro(startSecond: Int, number: Int) = TestVehicle(
        stops = line,
        startSecond = startSecond,
        metersPerSecond = 15.0,
        mode = TransitMode.METRO,
        route = "M1",
        number = number,
    )

    private fun underground(from: Int, to: Int, goesIn: Int, comesOut: Int) =
        fixes(0..goesIn) { entrance(from) } + fixes(comesOut..end) { entrance(to) }

    @Test
    fun enteringAndLeavingStationsMatchesATrainThatFits() {
        val fixes = underground(from = 1, to = 4, goesIn = 120, comesOut = train.arrivesAt(4) + 90)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M1", "M2", "M3", "M4"), result.singleRide().stopIds())
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun severalTrainsThatFitNeedNoQuestion() {
        val next = metro(startSecond = 220, number = 2)
        val coupled = metro(startSecond = 220, number = 3)
        val fixes = underground(from = 1, to = 4, goesIn = 120, comesOut = next.arrivesAt(4) + 60)
        val sightings = train.sightings(0..end) + next.sightings(0..end) + coupled.sightings(0..end)

        val ride = matcher.match(rideLog(fixes, sightings, end)).singleRide()

        assertFalse(ride.isUndecided)
        assertEquals("HSL:trip-M1-220", ride.options.single().vehicle?.tripId)
    }

    @Test
    fun aTrainThatArrivesAfterThePlayerCameOutIsNotChosen() {
        val next = metro(startSecond = 250, number = 2)
        val fixes = underground(from = 1, to = 4, goesIn = 120, comesOut = train.arrivesAt(4) + 130)
        val sightings = train.sightings(0..end) + next.sightings(0..end)

        val ride = matcher.match(rideLog(fixes, sightings, end)).singleRide()

        assertEquals("HSL:trip-M1-100", ride.options.single().vehicle?.tripId)
    }

    @Test
    fun wifiLocationsInStationsDoNotSplitTheRide() {
        fun near(station: Int, second: Int) = fixes(second..second) { line[station].spot.copy(north = 220.0) }
        val fixes = fixes(0..120) { entrance(1) } +
            near(2, train.arrivesAt(2) + 10) +
            near(3, train.arrivesAt(3) + 10) +
            fixes(train.arrivesAt(4) + 90..end) { entrance(4) }

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M1", "M2", "M3", "M4"), result.singleRide().stopIds())
    }

    @Test
    fun aSignalGapWhileWalkingBetweenCloseStationsIsNotARide() {
        val close = stopsEvery(spacing = 500, count = 5, prefix = "M")
        (0..230 step 10).forEach { phase ->
            val trains = (0..5).map { index ->
                TestVehicle(
                    stops = close,
                    startSecond = phase + index * 240,
                    metersPerSecond = 15.0,
                    mode = TransitMode.METRO,
                    route = "M1",
                    number = index + 1,
                )
            }
            // The player passes M1 after 185 seconds and M2 after 570.
            val gaps = (235..320 step 40).flatMap { lost -> (450..525 step 25).map { found -> lost..found } }
            gaps.forEach { gap ->
                listOf(0.0, 30.0, 60.0).forEach { side ->
                    val fixes = fixes(0..770) { Spot(500 + (it - 185) * 1.3, north = side) }
                        .filter { it.atEpochMillis !in gap.first.toMillis()..gap.last.toMillis() }

                    val result = matcher.match(rideLog(fixes, trains.flatMap { it.sightings(0..1_000) }, 770))

                    assertEquals("phase $phase gap $gap side $side", emptyList<Any>(), result.rides)
                }
            }
        }
    }

    @Test
    fun aRideOfOneStopBetweenCloseStationsCounts() {
        val close = stopsEvery(spacing = 500, count = 5, prefix = "M")
        val train =
            TestVehicle(close, startSecond = 250, metersPerSecond = 15.0, mode = TransitMode.METRO, route = "M1")
        listOf(60, 120, 180).forEach { wait ->
            val goesIn = train.arrivesAt(1) - wait
            val fixes = fixes(0..goesIn) { Spot(500.0 - (goesIn - it) * 1.3, north = 60.0) } +
                fixes(train.arrivesAt(2) + 90..900) {
                    Spot(1_000.0 + (it - train.arrivesAt(2) - 90) * 1.3, north = 60.0)
                }

            val result = matcher.match(rideLog(fixes, train.sightings(0..900), 900))

            assertEquals("wait $wait", listOf("M1", "M2"), result.singleRide().stopIds())
        }
    }

    @Test
    fun noTrainAtTheRightTimeIsRejected() {
        val late = metro(startSecond = 700, number = 2)
        val fixes = underground(from = 1, to = 4, goesIn = 120, comesOut = 520)

        assertRejected(
            matcher.match(rideLog(fixes, late.sightings(0..end), end)),
            RideRejectionReason.NO_MATCHING_VEHICLE,
        )
    }

    @Test
    fun aRideThatSurfacesIsCountedFromTheUndergroundStation() {
        val surfaces = train.leaves(3) + 20
        val ride = train.passenger(1, 5)
        val fixes = fixes(0..120) { entrance(1) } + fixes(surfaces..end, at = ride)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M1", "M2", "M3", "M4", "M5"), result.singleRide().stopIds())
    }

    @Test
    fun aRideThatGoesUndergroundIsCountedToTheExitStation() {
        val dives = train.leaves(1) + 40
        val fixes = fixes(0..dives, at = train.passenger(0, 5)) +
            fixes(train.arrivesAt(4) + 90..end) { entrance(4) }

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M0", "M1", "M2", "M3", "M4"), result.singleRide().stopIds())
    }

    @Test
    fun trainsAtTheEntryStationAreFollowedWhileThePlayerIsUnderground() {
        val now = train.leaves(2)

        val result = matcher.match(
            rideLog(fixes(0..120) { entrance(1) }, train.sightings(0..now), now, isFinished = false),
        )

        assertEquals(setOf(train.id), result.vehiclesToFollow)
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun walkingBetweenStationsAboveGroundIsNotARide() {
        val result = matcher.match(
            rideLog(fixes(0..end) { Spot(1_200.0 + it * 1.4, north = 60.0) }, train.sightings(0..end), end),
        )

        assertEquals(emptyList<Any>(), result.rides)
        assertEquals(emptyList<Any>(), result.rejected)
    }
}
