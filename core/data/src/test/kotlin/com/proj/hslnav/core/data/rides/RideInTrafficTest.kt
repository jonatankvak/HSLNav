package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo
import org.junit.Assert.assertEquals
import org.junit.Test

/** Things that real vehicles and phones do, found by replaying recorded HSL positions. */
class RideInTrafficTest {
    private val matcher = RideMatcher(acceptsFakeLocations = false)
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 8))
    private val train = TestVehicle(
        stops = stopsEvery(2_000, 6),
        metersPerSecond = 20.0,
        dwellSeconds = 40,
        mode = TransitMode.COMMUTER_RAIL,
        route = "K",
    )

    @Test
    fun oneStopWithARedLightCounts() = listOf(250, 300, 350).forEach { spacing ->
        val slow = TestVehicle(stopsEvery(spacing, 6), metersPerSecond = 5.5, pace = withRedLight)
        val end = slow.leaves(5) + 100
        listOf(5f, 15f).forEach { accuracy ->
            (0..4).forEach { phase ->
                val fixes = fixes(phase..end, accuracy, at = slow.passenger(2, 3))

                val result = matcher.match(rideLog(fixes, slow.sightings(0..end), end))

                assertEquals("$spacing m, accuracy $accuracy", listOf("S2", "S3"), result.singleRide().stopIds())
            }
        }
    }

    @Test
    fun aRideTooSlowToTellFromJoggingIsExplained() {
        val slow = TestVehicle(stopsEvery(spacing = 220, count = 6), metersPerSecond = 3.0)
        val end = slow.leaves(5) + 100

        val result = matcher.match(rideLog(fixes(0..end, at = slow.passenger(2, 3)), slow.sightings(0..end), end))

        assertEquals(emptyList<Any>(), result.rides)
        assertEquals(listOf(RideRejectionReason.NOT_CLEARLY_ON_BOARD), result.rejected.map { it.reason })
    }

    @Test
    fun theNextTramRightBehindIsNotTheOneThePlayerTook() = listOf(150, 200, 250, 400).forEach { spacing ->
        listOf(15, 20, 25, 30, 45, 60, 90).forEach { behind ->
            listOf(3, 4, 5).forEach { exit ->
                val first = TestVehicle(stopsEvery(spacing, 8), metersPerSecond = 7.0)
                val next =
                    TestVehicle(first.stops, startSecond = 60 + behind, metersPerSecond = 7.0, route = "6", number = 2)
                val end = next.leaves(7) + 100
                val sightings = first.sightings(0..end) + next.sightings(0..end)

                val result = matcher.match(rideLog(fixes(0..end, at = first.passenger(2, exit)), sightings, end))

                val name = "$spacing m, $behind s behind, exit $exit"
                assertEquals(name, listOf((2..exit).map { "S$it" }), result.rides.map { it.stopIds() })
                // Trams this close may need a question, but the right one comes first.
                assertEquals(name, first.id, result.singleRide().options.first().vehicle?.id)
            }
        }
    }

    @Test
    fun aRideStaysVisibleWhileItsExitIsSettled() = listOf(0, 18, 25, 40).forEach { gap ->
        val exit = tram.arrivesAt(4)
        (tram.arrivesAt(2)..exit + 300 step 5).forEach { now ->
            val fixes = fixes(0..now, at = tram.passenger(1, 4))
                .filter { it.atEpochMillis !in (exit + 15).toMillis()..(exit + 15 + gap).toMillis() }

            val result = matcher.match(rideLog(fixes, tram.sightings(0..now), now, isFinished = false))

            assertEquals("gap $gap, $now", 1, result.rides.size)
            assertEquals("gap $gap, $now", emptyList<Any>(), result.rejected)
        }
    }

    @Test
    fun walkingInsideATrainWithFewLocationsCounts() = listOf(5, 10, 15, 20).forEach { every ->
        listOf(-110.0, 0.0, 110.0).forEach { platform ->
            listOf(train.arrivesAt(4) - 5, train.leaves(5)).forEach { reportsEnd ->
                val end = train.leaves(5) + 200
                val ride = train.passenger(1, 4)
                val fixes = fixes(0..end, accuracy = 5f, every = every) { second ->
                    // Up to 28 meters back and forth, at walking speed.
                    val walked = (second % 40).let { if (it < 20) it else 40 - it } * 1.4
                    ride(second).let { it.copy(east = it.east + platform + walked) }
                }

                val result = matcher.match(rideLog(fixes, train.sightings(0..reportsEnd), end))

                assertEquals(
                    "every $every s at $platform m, reports end at $reportsEnd",
                    listOf("S1", "S2", "S3", "S4"),
                    result.singleRide().stopIds(),
                )
            }
        }
    }

    @Test
    fun walkingAwayAlongThePlatformWhileTheTrainWaitsCounts() = listOf(25, 40, 60).forEach { halt ->
        val waiting = TestVehicle(
            stops = stopsEvery(2_000, 6),
            metersPerSecond = 20.0,
            dwellSeconds = halt,
            mode = TransitMode.COMMUTER_RAIL,
            route = "K",
        )
        val end = waiting.leaves(5) + 200
        val exit = waiting.arrivesAt(4) + 5
        listOf(-110, -90, -75, 0, 75, 90, 110).forEach { platform ->
            val direction = if (platform < 0) -1.4 else 1.4
            val fixes = fixes(0..end) { second ->
                val walked = (second - exit).coerceIn(0, 200) * direction
                waiting.passenger(1, 4)(second).let { it.copy(east = it.east + platform + walked) }
            }

            val result = matcher.match(rideLog(fixes, waiting.sightings(0..end), end))

            assertEquals("halt $halt at $platform m", listOf("S1", "S2", "S3", "S4"), result.singleRide().stopIds())
        }
    }

    @Test
    fun tappingFinishWhileSteppingOffCounts() = listOf(10.0, 15.0).forEach { speed ->
        val quick = TestVehicle(tram.stops, metersPerSecond = speed, dwellSeconds = 2)
        (0..4).forEach { phase ->
            (3..20).forEach { wait ->
                val finish = quick.arrivesAt(4) + wait

                val result = matcher.match(
                    rideLog(fixes(phase..finish, at = quick.passenger(1, 4)), quick.sightings(0..finish), finish),
                )

                assertEquals("$speed m/s, wait $wait", (1..4).map { "S$it" }, result.singleRide().stopIds())
            }
        }
    }

    @Test
    fun reportsThatEndJustBeforeTheExitKeepTheRide() = (-15..5).forEach { from ->
        val end = tram.leaves(7) + 200
        val fixes = fixes(0..end, at = tram.passenger(1, 5))

        val result = matcher.match(rideLog(fixes, tram.sightings(0..tram.arrivesAt(5) + from), end))

        assertEquals("reports end at $from", (1..5).map { "S$it" }, result.singleRide().stopIds())
    }

    @Test
    fun finishingOnAMovingTrainNearAStationIsNotAnExit() {
        // Trains say they are at a station from far before it to far after it.
        val sightings = train.sightings(0..2_000).map { sighting ->
            val near = train.stops.firstOrNull { sighting.position.distanceMetersTo(it.spot.toGeoPoint()) <= 400 }
            sighting.copy(currentStopId = near?.id)
        }
        val finish = train.leaves(3) + 17

        val result = matcher.match(
            rideLog(
                fixes(0..finish, at = train.passenger(1, 5)),
                sightings.filter { it.positionAtEpochMillis <= finish.toMillis() },
                finish,
            ),
        )

        assertEquals(emptyList<Any>(), result.rides)
        assertEquals(listOf(RideRejectionReason.STILL_ON_BOARD), result.rejected.map { it.reason })
    }

    @Test
    fun aVehicleThatCatchesUpWithACarDidNotTakeThePlayerOn() {
        val end = train.leaves(5) + 100
        val passes = train.arrivesAt(3)
        val fixes = fixes(0..end) { second ->
            if (second <
                passes
            ) {
                train.spotAt(maxOf(second, train.leaves(1)))
            } else {
                Spot(6_000.0 + (second - passes) * 15.0)
            }
        }

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(emptyList<Any>(), result.rides)
    }
}
