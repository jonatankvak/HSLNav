package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.TransitMode
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideMatcherTest {
    private val matcher = RideMatcher()
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 8))
    private val end = 600

    @Test
    fun normalRideCountsEveryStopFromBoardingToExit() {
        val result = match(fixes(0..end, at = tram.passenger(boarding = 1, exit = 5)), tram.sightings(0..end))

        val ride = result.singleRide()
        assertEquals(RideStatus.VERIFIED, ride.status)
        assertEquals(listOf("S1", "S2", "S3", "S4", "S5"), ride.stopIds())
        assertEquals("4", ride.options.single().vehicle?.routeName)
        assertEquals("HSL:trip-4-60", ride.options.single().vehicle?.tripId)
        val visitedAt = ride.options.single().stops[2].visitedAtEpochMillis
        assertTrue(visitedAt in tram.arrivesAt(3).toMillis() - 5_000L..tram.leaves(3).toMillis())
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun normalRideSurvivesNoisyLocations() {
        repeat(20) { seed ->
            val random = Random(seed)
            val path = tram.passenger(boarding = 1, exit = 5)
            val noisy = fixes(0..end, accuracy = 25f) { second ->
                path(second).let {
                    Spot(it.east + random.nextDouble(-25.0, 25.0), it.north + random.nextDouble(-25.0, 25.0))
                }
            }

            assertEquals(
                "seed $seed",
                listOf("S1", "S2", "S3", "S4", "S5"),
                match(noisy, tram.sightings(0..end)).singleRide().stopIds(),
            )
        }
    }

    @Test
    fun theOrderOfTheLogDoesNotMatter() {
        val fixes = fixes(0..end, at = tram.passenger(1, 5))
        val sightings = tram.sightings(0..end)

        assertEquals(match(fixes, sightings), match(fixes.shuffled(Random(1)), sightings.shuffled(Random(2))))
    }

    @Test
    fun stopsAreFoundByPositionWhenTheFeedDoesNotReportThem() {
        val quiet = TestVehicle(tram.stops, reportsStops = false)

        val result = match(fixes(0..end, at = quiet.passenger(1, 4)), quiet.sightings(0..end))

        assertEquals(listOf("S1", "S2", "S3", "S4"), result.singleRide().stopIds())
    }

    @Test
    fun lateStartCountsFromTheFirstStopOnBoard() {
        val start = tram.leaves(1) + 15

        val result = match(fixes(start..end, at = tram.passenger(1, 5)), tram.sightings(start..end))

        assertEquals(listOf("S2", "S3", "S4", "S5"), result.singleRide().stopIds())
    }

    @Test
    fun rideInProgressCountsStopsSoFar() {
        val now = tram.leaves(3) + 10

        val result = match(
            fixes(0..now, at = tram.passenger(1, 6)),
            tram.sightings(0..now),
            endSecond = now,
            isFinished = false,
        )

        assertEquals(RideStatus.ONGOING, result.singleRide().status)
        assertEquals(listOf("S1", "S2", "S3"), result.singleRide().stopIds())
        assertEquals(setOf(tram.id), result.vehiclesToFollow)
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun finishingAtAStopEndsTheRideThere() {
        val now = tram.arrivesAt(4) + 5

        val result = match(fixes(0..now, at = tram.passenger(1, 6)), tram.sightings(0..now), endSecond = now)

        assertEquals(RideStatus.VERIFIED, result.singleRide().status)
        assertEquals(listOf("S1", "S2", "S3", "S4"), result.singleRide().stopIds())
    }

    @Test
    fun finishingBetweenStopsRejectsTheRide() {
        val now = tram.leaves(4) + 15

        val result = match(fixes(0..now, at = tram.passenger(1, 6)), tram.sightings(0..now), endSecond = now)

        assertRejected(result, RideRejectionReason.STILL_ON_BOARD)
        assertEquals(tram.id, result.rejected.single().vehicle?.id)
    }

    @Test
    fun finishingRightAfterGettingOffCountsTheRide() {
        val now = tram.leaves(4) + 15

        val result = match(fixes(0..now, at = tram.passenger(1, 4)), tram.sightings(0..now), endSecond = now)

        assertEquals(listOf("S1", "S2", "S3", "S4"), result.singleRide().stopIds())
    }

    @Test
    fun nothingIsRejectedBeforeTheExitIsClear() {
        val passes = tram.arrivesAt(4)
        val car = { second: Int ->
            if (second < passes) tram.spotAt(second) else Spot(tram.stops[4].spot.east + (second - passes) * 12.0)
        }
        fun rejectedAt(second: Int) = match(
            fixes(tram.leaves(1)..second, at = car),
            tram.sightings(0..second),
            endSecond = second,
            isFinished = false,
        ).rejected.map { it.reason }

        assertEquals(emptyList<Any>(), rejectedAt(passes + 30))
        assertEquals(listOf(RideRejectionReason.NOT_LEFT_AT_STOP), rejectedAt(passes + 150))
    }

    @Test
    fun rideToTheEndOfTheLineCounts() {
        val end = tram.arrivesAt(7) + 200

        val result = match(fixes(0..end, at = tram.passenger(5, 7)), tram.sightings(0..end), endSecond = end)

        assertEquals(listOf("S5", "S6", "S7"), result.singleRide().stopIds())
    }

    @Test
    fun transferMakesTwoRidesAndTheWalkBetweenEarnsNothing() {
        val exit = tram.arrivesAt(4) + 5
        val crossing = stopsEvery(spacing = 400, count = 6, prefix = "B").map {
            it.copy(spot = Spot(east = 1_800.0, north = it.spot.east))
        }
        val bus = TestVehicle(crossing, startSecond = exit + 200, mode = TransitMode.BUS, route = "55", number = 2)
        val end = bus.leaves(3) + 120
        val walk = { second: Int ->
            between(tram.stops[4].spot, crossing[0].spot, ((second - exit) / 150.0).coerceIn(0.0, 1.0))
        }
        val fixes = fixes(0..end) { second ->
            if (second < exit + 150) {
                if (second < exit) tram.passenger(1, 4)(second) else walk(second)
            } else {
                bus.passenger(0, 3)(second)
            }
        }

        val result = match(fixes, tram.sightings(0..end) + bus.sightings(0..end), endSecond = end)

        assertEquals(listOf("4", "55"), result.rides.map { it.options.single().vehicle?.routeName })
        assertEquals(listOf("S1", "S2", "S3", "S4"), result.rides[0].stopIds())
        assertEquals(listOf("B0", "B1", "B2", "B3"), result.rides[1].stopIds())
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun twoVehiclesWithDifferentStopsAreReportedAsAChoice() {
        val local = TestVehicle(stopsEvery(400, 6), route = "4")
        // Runs right behind, but skips stops the other one serves.
        val express = TestVehicle(
            stops = listOf(local.stops[0], TestStop("X2", local.stops[2].spot), local.stops[4]),
            startSecond = 60,
            metersPerSecond = 800.0 / (local.arrivesAt(2) - local.leaves(0)),
            route = "10",
            number = 2,
        )
        val end = local.leaves(4) + 120

        val result = match(
            fixes(0..end, at = local.passenger(0, 4)),
            // Both report the same places, so nothing can tell them apart.
            local.sightings(0..end) + express.withPositionsOf(local, 0..end),
            endSecond = end,
        )

        val ride = result.singleRide()
        assertTrue(ride.isUndecided)
        assertEquals(setOf("4", "10"), ride.options.map { it.vehicle?.routeName }.toSet())
        assertEquals(listOf("S0", "S4"), ride.sharedRide()?.stops?.map { it.stop.location.id })
        assertNull(ride.sharedRide()?.vehicle)
        assertEquals(emptyList<Any>(), result.rejected)
    }

    /**
     * The local tram pulls ahead between two stops and is caught up with again, so it matches twice. The
     * express leaves first and is there all the time, so both parts are compared with it.
     */
    @Test
    fun twoStretchesWithOneVehicleAreNotAChoice() {
        val express = TestVehicle(stopsEvery(spacing = 2_400, count = 2), dwellSeconds = 4, route = "7", number = 7)
        val local = TestVehicle(
            stops = stopsEvery(spacing = 800, count = 4),
            dwellSeconds = 5,
            route = "4",
            number = 4,
            pace = { share -> if (share in 0.3..0.7) share + 0.25 else share },
        )
        val now = local.leaves(1) + 5

        val result = matcher.match(
            rideLog(
                fixes = fixes(0..now, at = express.passenger(0, 1)),
                sightings = express.sightings(0..now) + local.sightings(0..now),
                endSecond = now,
                isFinished = false,
            ),
        )

        val options = result.rides.single().options
        assertEquals(listOf("4", "7"), options.mapNotNull { it.vehicle?.routeName }.sorted())
    }

    @Test
    fun twoVehiclesWithTheSameStopsNeedNoQuestion() {
        val behind = TestVehicle(tram.stops, startSecond = 63, route = "5", number = 2)

        val result = match(
            fixes(0..end, at = tram.passenger(1, 5)),
            tram.sightings(0..end) + behind.sightings(0..end),
        )

        assertFalse(result.singleRide().isUndecided)
        assertEquals(listOf("4", "5"), result.singleRide().options.map { it.vehicle?.routeName })
    }

    @Test
    fun twoVehiclesWithTheSameStationsNeedNoQuestionWhenThePlatformsDiffer() {
        val first = TestVehicle(tram.stops.map { it.copy(id = "${it.id}-1", station = it.id) })
        val second =
            TestVehicle(tram.stops.map { it.copy(id = "${it.id}-2", station = it.id) }, route = "5", number = 2)

        val result = match(
            fixes(0..end, at = first.passenger(1, 5)),
            first.sightings(0..end) + second.sightings(0..end),
        )

        val ride = result.singleRide()
        assertFalse(ride.isUndecided)
        assertEquals(
            listOf("S1", "S2", "S3", "S4", "S5"),
            ride.options.first().transitLocationIds.toList(),
        )
    }

    @Test
    fun aVehicleThatOnlySharesPartOfTheWayIsNotAChoice() {
        val branching = tram.stops.take(4) + stopsEvery(400, 4, prefix = "N", north = 0.0).mapIndexed { index, stop ->
            stop.copy(spot = Spot(tram.stops[3].spot.east, (index + 1) * 400.0))
        }
        val other = TestVehicle(branching, startSecond = 63, route = "10", number = 2)

        val result = match(
            fixes(0..end, at = tram.passenger(1, 6)),
            tram.sightings(0..end) + other.sightings(0..end),
        )

        assertEquals("4", result.singleRide().options.single().vehicle?.routeName)
        assertEquals(listOf("S1", "S2", "S3", "S4", "S5", "S6"), result.singleRide().stopIds())
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun standingAtAStopIsNotARide() {
        val result = match(fixes(0..end) { tram.stops[2].spot }, tram.sightings(0..end))

        assertEquals(emptyList<Any>(), result.rides)
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun walkingAlongTheLineIsNotARide() {
        val result = match(fixes(0..end) { Spot(it * 1.4) }, tram.sightings(0..end))

        assertEquals(emptyList<Any>(), result.rides)
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun drivingBesideAVehicleIsRejected() {
        val passes = tram.arrivesAt(4)
        val car = { second: Int ->
            // Keeps up with the tram, then drives on while the tram waits at its stop.
            if (second < passes) tram.spotAt(second) else Spot(tram.stops[4].spot.east + (second - passes) * 12.0)
        }

        val result = match(fixes(tram.leaves(1)..end, at = car), tram.sightings(0..end))

        assertRejected(result, RideRejectionReason.NOT_LEFT_AT_STOP)
    }

    @Test
    fun turningOffBetweenStopsIsRejected() {
        val turns = tram.leaves(3) + 20
        val car = { second: Int ->
            if (second < turns) tram.spotAt(second) else Spot(tram.spotAt(turns).east, (second - turns) * 12.0)
        }

        assertRejected(
            match(fixes(tram.leaves(1)..end, at = car), tram.sightings(0..end)),
            RideRejectionReason.NOT_LEFT_AT_STOP,
        )
    }

    @Test
    fun drivingWithNoVehicleNearIsExplained() {
        val result = match(fixes(0..end) { Spot(it * 12.0, north = 2_000.0) }, tram.sightings(0..end))

        assertRejected(result, RideRejectionReason.NO_MATCHING_VEHICLE)
        assertNull(result.rejected.single().vehicle)
    }

    @Test
    fun aShortSignalGapDoesNotSplitTheRide() {
        val gap = tram.leaves(2)..tram.leaves(3) + 10
        val fixes = fixes(0..end, at = tram.passenger(1, 5)).filter { it.second() !in gap }

        val result = match(fixes, tram.sightings(0..end))

        assertEquals(listOf("S1", "S2", "S3", "S4", "S5"), result.singleRide().stopIds())
    }

    @Test
    fun losingTheSignalAroundTheExitStillFindsIt() {
        val gap = tram.leaves(4)..tram.arrivesAt(5) + 60
        val fixes = fixes(0..end, at = tram.passenger(1, 5)).filter { it.second() !in gap }

        assertEquals(listOf("S1", "S2", "S3", "S4", "S5"), match(fixes, tram.sightings(0..end)).singleRide().stopIds())
    }

    @Test
    fun anOfflineMiddleIsPartOfTheRide() {
        val gap = tram.leaves(2)..tram.leaves(4)

        val result = match(
            fixes(0..end, at = tram.passenger(1, 6)),
            tram.sightings(0..end).without(gap),
            offline = listOf(offline(gap.first, gap.last)),
        )

        assertEquals(listOf("S1", "S2", "S3", "S4", "S5", "S6"), result.singleRide().stopIds())
    }

    @Test
    fun anOfflineEndWaitsUntilThePhoneIsOnline() {
        val lost = tram.leaves(3) + 10
        val fixes = fixes(0..end, at = tram.passenger(1, 5))

        val whileOffline = match(
            fixes,
            tram.sightings(0..lost),
            offline = listOf(offline(lost, null)),
        )
        val onlineAgain = match(
            fixes,
            tram.sightings(0..lost) + tram.sightings(tram.arrivesAt(7)..end + 60),
            offline = listOf(offline(lost, tram.arrivesAt(7))),
        )

        assertEquals(RideStatus.PENDING, whileOffline.singleRide().status)
        assertEquals(setOf(tram.id), whileOffline.vehiclesToFollow)
        assertEquals(RideStatus.VERIFIED, onlineAgain.singleRide().status)
        assertEquals(listOf("S1", "S2", "S3", "S4", "S5"), onlineAgain.singleRide().stopIds())
    }

    @Test
    fun anOfflineEndIsRejectedWhenTheVehicleWasStillBehind() {
        val lost = tram.leaves(3) + 10
        // The vehicle broke down where it was last seen.
        val stuck = tram.sightings(lost..lost).single()
        val later = (400..end + 60 step 10).map { stuck.copy(positionAtEpochMillis = it.toMillis()) }

        val result = match(
            fixes(0..end, at = tram.passenger(1, 6)),
            tram.sightings(0..lost) + later,
            offline = listOf(offline(lost, 400)),
        )

        assertRejected(result, RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED)
    }

    @Test
    fun walkingOnAfterGoingOfflineAddsNoStops() {
        val lost = tram.arrivesAt(3) + 5
        val fixes = fixes(0..1_200) { second ->
            if (second < lost) tram.passenger(1, 3)(second) else Spot(1_200.0 + (second - lost) * 1.4)
        }

        val result = match(
            fixes,
            tram.sightings(0..lost),
            endSecond = 1_200,
            offline = listOf(offline(lost, 1_100)),
        )

        assertEquals(listOf("S1", "S2", "S3"), result.singleRide().stopIds())
    }

    @Test
    fun anOfflineBoardingIsFoundFromTheSavedLocations() {
        val online = tram.leaves(3) + 10

        val result = match(
            fixes(0..end, at = tram.passenger(1, 6)),
            tram.sightings(online..end),
            offline = listOf(offline(0, online)),
        )

        assertEquals(listOf("S1", "S2", "S3", "S4", "S5", "S6"), result.singleRide().stopIds())
    }

    @Test
    fun aRideNeverMatchedOnlineIsRejected() {
        val result = match(
            fixes(0..end, at = tram.passenger(1, 6)),
            emptyList(),
            offline = listOf(offline(0, end - 20)),
        )

        assertRejected(result, RideRejectionReason.NEVER_MATCHED_ONLINE)
    }

    @Test
    fun aVehicleWithoutAKnownTripIsRejected() {
        val unknown = TestVehicle(tram.stops, knowsTrip = false)

        assertRejected(
            match(fixes(0..end, at = unknown.passenger(1, 5)), unknown.sightings(0..end)),
            RideRejectionReason.TRIP_UNKNOWN,
        )
    }

    @Test
    fun fakeLocationsAreRejected() {
        val fake = fixes(0..end, isFake = true, at = tram.passenger(1, 5))

        assertRejected(match(fake, tram.sightings(0..end)), RideRejectionReason.FAKE_LOCATION)
    }

    @Test
    fun aLoopCountsItsLastStopOnlyWhenReached() {
        val corners = listOf(Spot(0.0), Spot(500.0), Spot(500.0, 500.0), Spot(0.0, 500.0), Spot(0.0))
        val ids = listOf("L0", "L1", "L2", "L3", "L0")
        val loop = TestVehicle(corners.mapIndexed { index, spot -> TestStop(ids[index], spot) })
        val end = loop.leaves(4) + 120

        val outbound = match(fixes(0..end, at = loop.passenger(0, 2)), loop.sightings(0..end), endSecond = end)
        val lateStart = loop.leaves(2) + 10
        val inbound =
            match(fixes(lateStart..end, at = loop.passenger(2, 4)), loop.sightings(lateStart..end), endSecond = end)

        assertEquals(listOf("L0", "L1", "L2"), outbound.singleRide().stopIds())
        assertEquals(listOf("L3", "L0"), inbound.singleRide().stopIds())
    }

    private fun match(
        fixes: List<PlayerFix>,
        sightings: List<LiveVehicle>,
        endSecond: Int = end,
        offline: List<OfflinePeriod> = emptyList(),
        isFinished: Boolean = true,
    ) = matcher.match(rideLog(fixes, sightings, endSecond, offline, isFinished))
}

internal fun assertRejected(result: RideMatches, reason: RideRejectionReason) {
    assertEquals(emptyList<Any>(), result.rides)
    assertEquals(listOf(reason), result.rejected.map { it.reason })
}

internal fun RideMatches.singleRide(): MatchedRide {
    assertEquals("Rides in $this", 1, rides.size)
    return rides.single()
}

internal fun MatchedRide.stopIds(): List<String> = options.first().stops.map { it.stop.location.id }

private fun List<LiveVehicle>.without(seconds: IntRange) =
    filter { it.positionAtEpochMillis !in seconds.first.toMillis()..seconds.last.toMillis() }

private fun PlayerFix.second(): Int = ((atEpochMillis - 0.toMillis()) / 1_000).toInt()
