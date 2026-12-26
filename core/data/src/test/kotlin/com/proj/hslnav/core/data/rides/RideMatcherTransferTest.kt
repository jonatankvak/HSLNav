package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** Rides that end close to the start of the next one, and exits the phone cannot see well. */
class RideMatcherTransferTest {
    private val matcher = RideMatcher(acceptsFakeLocations = false)
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 8))

    /** Crosses the tram line next to stop [at], heading north. */
    private fun busFrom(at: Int, startSecond: Int, dwellSeconds: Int = 20) = TestVehicle(
        stops = stopsEvery(400, 6, prefix = "B").map { stop ->
            stop.copy(spot = Spot(tram.stops[at].spot.east + 15, stop.spot.east))
        },
        startSecond = startSecond,
        dwellSeconds = dwellSeconds,
        mode = TransitMode.BUS,
        route = "55",
        number = 2,
    )

    private fun match(first: TestVehicle, second: TestVehicle, player: (Int) -> Spot): RideMatches {
        val end = second.leaves(5) + 100
        return matcher.match(
            rideLog(fixes(0..end, at = player), first.sightings(0..end) + second.sightings(0..end), end),
        )
    }

    @Test
    fun aQuickTransferKeepsBothRides() = listOf(0, 5, 10, 20, 40).forEach { wait ->
        // The bus stands at the shared stop and leaves this long after the tram does.
        val bus = busFrom(at = 4, startSecond = tram.arrivesAt(4) - 20, dwellSeconds = 40 + wait)

        val result = match(tram, bus) { second ->
            if (second < tram.arrivesAt(4) + 10) tram.passenger(1, 4)(second) else bus.passenger(0, 3)(second)
        }

        assertEquals("wait $wait", listOf("S1", "S2", "S3", "S4"), result.rides.first().stopIds())
        assertEquals("wait $wait", listOf("B0", "B1", "B2", "B3"), result.rides.last().stopIds())
        assertEquals("wait $wait", 2, result.rides.size)
        assertEquals("wait $wait", emptyList<Any>(), result.rejected)
    }

    @Test
    fun leavingWhileTheFirstVehicleStillStandsKeepsBothRides() = listOf(3, 5).forEach { boarding ->
        val line = TestVehicle(tram.stops.take(7), dwellSeconds = 20, lastDwellSeconds = 240)
        val bus = busFrom(at = 6, startSecond = line.arrivesAt(6) + 60)

        val result = match(line, bus) { second ->
            if (second < line.arrivesAt(6) + 30) line.passenger(boarding, 6)(second) else bus.passenger(0, 1)(second)
        }

        assertEquals((boarding..6).map { "S$it" }, result.rides.first().stopIds())
        assertEquals(listOf("B0", "B1"), result.rides.last().stopIds())
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun stayingOnBoardForTheNextTripMakesTwoRides() {
        val back = TestVehicle(
            stops = tram.stops.reversed().map { it.copy(id = "R${it.id}") },
            startSecond = tram.leaves(7) + 1,
            route = "3",
        )

        val result = match(tram, back) { second ->
            if (second <= tram.leaves(7)) tram.passenger(4, 7)(second) else back.passenger(0, 2)(second)
        }

        assertEquals(listOf("S4", "S5", "S6", "S7"), result.rides.first().stopIds())
        assertEquals(listOf("RS7", "RS6", "RS5"), result.rides.last().stopIds())
    }

    @Test
    fun goingUndergroundRightAfterTheBusKeepsBothRides() = listOf(20, 40, 60).forEach { wait ->
        val stations = stopsEvery(1_200, 5, prefix = "M").map { it.copy(spot = Spot(1_650.0, it.spot.east)) }
        val metro = TestVehicle(
            stations,
            startSecond = tram.arrivesAt(4) + 200,
            metersPerSecond = 15.0,
            mode = TransitMode.METRO,
            route = "M1",
            number = 3,
        )
        val surfaces = metro.arrivesAt(3) + 60
        val fixes = fixes(0..tram.arrivesAt(4) + wait, at = tram.passenger(1, 4)) +
            fixes(surfaces..surfaces + 200) { stations[3].spot }

        val result = matcher.match(
            rideLog(fixes, tram.sightings(0..surfaces) + metro.sightings(0..surfaces), surfaces + 200),
        )

        assertEquals("wait $wait", listOf("S1", "S2", "S3", "S4"), result.rides.first().stopIds())
        assertEquals("wait $wait", listOf("M0", "M1", "M2", "M3"), result.rides.last().stopIds())
        assertEquals("wait $wait", emptyList<Any>(), result.rejected)
    }

    @Test
    fun losingTheSignalAfterGettingOffKeepsTheRide() = listOf(5, 15, 25, 35).forEach { lost ->
        val fixes = fixes(0..tram.arrivesAt(4) + lost, at = tram.passenger(1, 4)) +
            fixes(1_300..1_500) { Spot(1_600.0, 8_000.0) }

        val result = matcher.match(rideLog(fixes, tram.sightings(0..1_500), 1_500))

        assertEquals("lost after $lost", listOf("S1", "S2", "S3", "S4"), result.singleRide().stopIds())
    }

    @Test
    fun aFinishedResultDoesNotChangeLater() = listOf(4, 7).forEach { exit ->
        val fixes = fixes(0..tram.arrivesAt(exit) + 5, at = tram.passenger(1, exit))

        val results = listOf(5, 60, 240, 900, 80_000).map { later ->
            val now = tram.arrivesAt(exit) + later
            matcher.match(rideLog(fixes, tram.sightings(0..minOf(now, 2_000)), now))
        }

        assertEquals((1..exit).map { "S$it" }, results.first().singleRide().stopIds())
        assertEquals(1, results.map { it.rides to it.rejected }.toSet().size)
    }

    @Test
    fun aSignalGapAtTheExitUsesTheVehiclesOwnStops() {
        val exit = tram.arrivesAt(5)
        val fixes = fixes(0..exit + 300) { second ->
            if (second < exit) tram.passenger(1, 5)(second) else Spot(2_000.0, (second - exit) * 1.4)
        }.filter { it.atEpochMillis !in (exit - 20).toMillis()..(exit + 60).toMillis() }

        val result = matcher.match(rideLog(fixes, tram.sightings(0..900), exit + 300))

        assertEquals(listOf("S1", "S2", "S3", "S4", "S5"), result.singleRide().stopIds())
    }

    @Test
    fun aVehicleTakenOfflineAfterALongWaitIsNotTheFirstOne() {
        val lost = tram.leaves(2) + 20
        val next = TestVehicle(tram.stops, startSecond = tram.leaves(3) + 420, route = "10", number = 2)
        val end = next.arrivesAt(6) + 200
        val fixes = fixes(0..end) { second ->
            if (second < tram.arrivesAt(3) + 30) tram.passenger(1, 3)(second) else next.passenger(3, 6)(second)
        }

        val result = matcher.match(
            rideLog(fixes, tram.sightings(0..lost), end, offline = listOf(offline(lost, end - 10))),
        )

        assertEquals(listOf("S1", "S2", "S3"), result.singleRide().stopIds())
        assertEquals(listOf(RideRejectionReason.NEVER_MATCHED_ONLINE), result.rejected.map { it.reason })
    }

    @Test
    fun travelBeforeALongWaitIsNotAddedToTheNextRide() {
        val next = TestVehicle(tram.stops, startSecond = 800)
        val online = next.leaves(3) + 20
        val end = next.arrivesAt(6) + 200
        val fixes = fixes(0..end) { second ->
            if (second < 400) Spot(minOf(second * 12.0, 1_200.0)) else next.passenger(3, 6)(second)
        }

        val result = matcher.match(
            rideLog(fixes, next.sightings(online..end), end, offline = listOf(offline(0, online))),
        )

        assertEquals(listOf("S3", "S4", "S5", "S6"), result.singleRide().stopIds())
    }

    @Test
    fun comingOnlineAtAStopStillFindsTheOfflineBoarding() = (0..40 step 5).forEach { after ->
        val online = tram.arrivesAt(3) + after

        val result = matcher.match(
            rideLog(
                fixes(0..700, at = tram.passenger(1, 6)),
                tram.sightings(online..700),
                700,
                offline = listOf(offline(0, online)),
            ),
        )

        assertEquals("online after $after", (1..6).map { "S$it" }, result.singleRide().stopIds())
        assertEquals("online after $after", emptyList<Any>(), result.rejected)
        result.singleRide().options.single().stops.forEachIndexed { index, stop ->
            val stand = (tram.arrivesAt(index + 1) - 10).toMillis()..(tram.leaves(index + 1) + 10).toMillis()
            assertEquals("S${index + 1} online after $after", true, stop.visitedAtEpochMillis in stand)
        }
    }

    @Test
    fun anEarlierLapWithoutATripDoesNotAffectTheNext() {
        val early = TestVehicle(tram.stops, startSecond = 60, knowsTrip = false)
        val late = TestVehicle(tram.stops, startSecond = 3_600)
        val end = late.arrivesAt(6) + 200

        val result = matcher.match(
            rideLog(
                fixes(3_300..end, at = late.passenger(1, 6)),
                early.sightings(early.arrivesAt(4)..early.leaves(4)) + late.sightings(3_300..end),
                end,
            ),
        )

        assertEquals((1..6).map { "S$it" }, result.singleRide().stopIds())
    }

    @Test
    fun nothingIsRejectedWhileALateStartHasNoStopYet() {
        val bus = TestVehicle(stopsEvery(3_000, 4), metersPerSecond = 15.0, mode = TransitMode.BUS)
        val start = bus.leaves(1) + 20
        val now = bus.arrivesAt(2) - 10

        val result = matcher.match(
            rideLog(fixes(start..now, at = bus.passenger(0, 3)), bus.sightings(start..now), now, isFinished = false),
        )

        assertEquals(emptyList<Any>(), result.rejected)
        assertEquals(setOf(bus.id), result.vehiclesToFollow)
    }

    @Test
    fun aTrainToAnUndergroundStationCountsToTheEnd() {
        val train = TestVehicle(
            stopsEvery(2_000, 5),
            metersPerSecond = 20.0,
            mode = TransitMode.COMMUTER_RAIL,
            route = "I",
        )
        val dives = train.leaves(2) + 30
        val surfaces = train.arrivesAt(4) + 240
        val fixes = fixes(0..dives, at = train.passenger(1, 4)) +
            fixes(surfaces..surfaces + 200) { Spot(8_000.0, 140.0) }

        val result = matcher.match(rideLog(fixes, train.sightings(0..surfaces), surfaces + 200))

        assertEquals(RideStatus.VERIFIED, result.singleRide().status)
        assertEquals(listOf("S1", "S2", "S3", "S4"), result.singleRide().stopIds())
    }
}
