package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.TransitMode
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What counts as proof of a **Ride**, and what must never count. */
class RideEvidenceTest {
    private val matcher = RideMatcher(acceptsFakeLocations = false)
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 9))
    private val end = tram.leaves(8) + 200

    private fun lostSignal(gap: IntRange, end: Int = this.end, player: (Int) -> Spot) =
        fixes(0..end, at = player).filter { it.atEpochMillis !in gap.first.toMillis()..gap.last.toMillis() }

    /** Leaves stop S4 on another street [secondsAfterTram] after the tram does. */
    private fun busFromS4(secondsAfterTram: Int, knowsTrip: Boolean = true): TestVehicle {
        fun startingAt(second: Int) = TestVehicle(
            stops = stopsEvery(400, 6, prefix = "B").map { it.copy(spot = Spot(1_615.0, it.spot.east)) },
            startSecond = second,
            mode = TransitMode.BUS,
            route = "55",
            number = 2,
            knowsTrip = knowsTrip,
        )
        return startingAt(tram.leaves(4) + secondsAfterTram - 20)
    }

    private fun changeTo(bus: TestVehicle): (Int) -> Spot = { second ->
        if (second < tram.arrivesAt(4) + 10) tram.passenger(1, 4)(second) else bus.passenger(0, 5)(second)
    }

    @Test
    fun aRideIsKeptWhenTheNextOneIsRejected() = listOf(0, 5, 20).forEach { wait ->
        val known = busFromS4(wait)
        val finishes = listOf(known.leaves(0) + 28, known.leaves(1) + 20)
        val results = finishes.flatMap { finish ->
            listOf(known, busFromS4(wait, knowsTrip = false)).map { bus ->
                matcher.match(
                    rideLog(
                        fixes(0..finish, at = changeTo(bus)),
                        tram.sightings(0..finish) + bus.sightings(0..finish),
                        finish,
                    ),
                )
            }
        }

        results.forEach { assertEquals("wait $wait", listOf("S1", "S2", "S3", "S4"), it.singleRide().stopIds()) }
    }

    @Test
    fun aRideIsNeverRejectedWhileTheNextVehicleIsLookedUp() = listOf(-10, 0, 10).forEach { wait ->
        val bus = busFromS4(wait)
        (tram.arrivesAt(4)..bus.arrivesAt(2) step 5).forEach { now ->
            val sightings = tram.sightings(0..now) +
                bus.sightings(0..now).map { if (now < tram.arrivesAt(4) + 40) it.copy(trip = null) else it }

            val result = matcher.match(
                rideLog(fixes(0..now, at = changeTo(bus)), sightings, now, isFinished = false),
            )

            assertEquals("wait $wait, now $now", emptyList<Any>(), result.rejected)
        }
    }

    @Test
    fun joggingAlongTheLineIsNotARide() {
        val trams = (0..5).map { TestVehicle(tram.stops, startSecond = it * 300, metersPerSecond = 7.0, number = it) }
        val sightings = trams.flatMap { it.sightings(0..1_400) }
        listOf(1.4, 2.2, 2.8, 3.3, 3.9).forEach { speed ->
            (0..600 step 30).forEach { start ->
                val fixes = fixes(0..1_400) { Spot(start + it * speed) }

                val result = matcher.match(rideLog(fixes, sightings, 1_400))

                assertEquals("$speed m/s from $start", emptyList<Any>(), result.rides)
                assertEquals("$speed m/s from $start", emptyList<Any>(), result.rejected)
            }
        }
    }

    @Test
    fun waitingWithInaccurateLocationsIsNotARide() {
        val random = Random(1)
        repeat(30) { attempt ->
            val fixes = fixes(0..end, accuracy = 60f) {
                Spot(800 + random.nextDouble(-60.0, 60.0), random.nextDouble(-60.0, 60.0))
            }

            val result = matcher.match(rideLog(fixes, tram.sightings(0..end), end))

            assertEquals("attempt $attempt", emptyList<Any>(), result.rides + result.rejected)
        }
    }

    @Test
    fun walkingPastAStandingTrainIsNotARide() {
        val train = TestVehicle(
            stopsEvery(2_000, 3),
            startSecond = -600,
            dwellSeconds = 1_200,
            mode = TransitMode.COMMUTER_RAIL,
        )

        val result = matcher.match(
            rideLog(fixes(0..500) { Spot(-300 + it * 1.4) }, train.sightings(0..500), 500),
        )

        assertEquals(emptyList<Any>(), result.rides + result.rejected)
    }

    @Test
    fun changingOnTheSameStreetDuringASignalGapKeepsBothRides() = listOf(50, 75, 100).forEach { lost ->
        listOf(60, 75, 105, 120, 240).forEach { behind ->
            val next = TestVehicle(
                stops = tram.stops,
                startSecond = 60 + behind,
                route = "9",
                number = 2,
            )
            val gap = tram.arrivesAt(3) + 5..tram.arrivesAt(3) + 5 + lost
            val end = next.leaves(8) + 100
            val fixes = lostSignal(gap, end) { second ->
                if (second < tram.arrivesAt(3) + 10) tram.passenger(1, 3)(second) else next.passenger(3, 8)(second)
            }

            val result = matcher.match(
                rideLog(fixes, tram.sightings(0..end) + next.sightings(0..end), end),
            )

            assertEquals(
                "lost $lost, behind $behind",
                listOf(listOf("S1", "S2", "S3"), listOf("S3", "S4", "S5", "S6", "S7", "S8")),
                result.rides.map { it.stopIds() },
            )
            assertEquals("lost $lost, behind $behind", emptyList<Any>(), result.rejected)
        }
    }

    @Test
    fun walkingDuringASignalGapEarnsNoStops() {
        val exit = tram.arrivesAt(3)
        val after = lostSignal(exit + 10..exit + 610) { second ->
            if (second < exit + 10) tram.passenger(1, 3)(second) else tram.stops[5].spot
        }
        val late = TestVehicle(tram.stops, startSecond = 700)
        val board = late.leaves(3)
        val before =
            fixes(0..board - 640) { tram.stops[1].spot } + fixes(board + 20..end + 700, at = late.passenger(3, 6))

        val afterRide = matcher.match(rideLog(after, tram.sightings(0..end), exit + 700))
        val beforeRide = matcher.match(rideLog(before, late.sightings(0..end + 700), end + 700))

        assertEquals(listOf("S1", "S2", "S3"), afterRide.singleRide().stopIds())
        assertEquals(listOf("S3", "S4", "S5", "S6"), beforeRide.singleRide().stopIds())
    }

    @Test
    fun aSignalGapAroundTheExitKeepsTheRide() = (20..120 step 10).forEach { length ->
        (-25..15 step 5).forEach { from ->
            val lost = tram.arrivesAt(5) + from
            val fixes = lostSignal(lost..lost + length, player = tram.passenger(1, 5))

            val result = matcher.match(rideLog(fixes, tram.sightings(0..end), end))

            assertEquals("$length seconds from $from", (1..5).map { "S$it" }, result.singleRide().stopIds())
        }
    }

    @Test
    fun drivingAwayDuringASignalGapIsNotARide() = listOf(20, 40, 60, 120).forEach { length ->
        val turns = tram.leaves(3) + 20
        val fixes = lostSignal(turns..turns + length) { second ->
            if (second < turns) tram.spotAt(second) else Spot(tram.spotAt(turns).east, (second - turns) * 14.0)
        }

        val result = matcher.match(rideLog(fixes, tram.sightings(0..end), end))

        assertEquals("$length seconds", emptyList<Any>(), result.rides)
        assertEquals("$length seconds", 1, result.rejected.size)
    }

    @Test
    fun aTrainRideEndsWhereThePlayerComesUp() = listOf(140.0, 170.0, 250.0).forEach { distance ->
        val train = TestVehicle(
            stopsEvery(2_000, 5),
            metersPerSecond = 20.0,
            mode = TransitMode.COMMUTER_RAIL,
            route = "I",
        )
        listOf(train.leaves(2) - 5, train.leaves(2) + 30).forEach { dives ->
            val surfaces = train.arrivesAt(4) + 240
            val fixes = fixes(0..dives, at = train.passenger(1, 4)) +
                fixes(surfaces..surfaces + 200) { Spot(8_000.0, distance) }

            val result = matcher.match(rideLog(fixes, train.sightings(0..surfaces + 200), surfaces + 200))

            assertEquals("$distance m", listOf("S1", "S2", "S3", "S4"), result.singleRide().stopIds())
        }
    }

    @Test
    fun aFastBusBoardedOfflineIsFound() = listOf(13.0, 18.0, 22.0).forEach { speed ->
        val bus = TestVehicle(stopsEvery(900, 8), metersPerSecond = speed, dwellSeconds = 10, mode = TransitMode.BUS)
        (bus.leaves(3)..bus.arrivesAt(4) step 3).forEach { online ->
            val result = matcher.match(
                rideLog(
                    fixes(0..bus.leaves(6) + 200, at = bus.passenger(1, 6)),
                    bus.sightings(online..bus.leaves(6) + 200),
                    bus.leaves(6) + 200,
                    offline = listOf(offline(0, online)),
                ),
            )

            assertEquals("$speed m/s, online at $online", (1..6).map { "S$it" }, result.singleRide().stopIds())
        }
    }

    @Test
    fun aRideStaysOngoingWhileTheVehicleIsNotReported() {
        val silent = tram.leaves(2) + 5..tram.arrivesAt(6)
        val statuses = (tram.arrivesAt(2)..tram.leaves(6) step 10).map { now ->
            matcher.match(
                rideLog(
                    fixes(0..now, at = tram.passenger(1, 7)),
                    tram.sightings(0..now).filter {
                        it.positionAtEpochMillis !in
                            silent.first.toMillis()..silent.last.toMillis()
                    },
                    now,
                    isFinished = false,
                ),
            ).singleRide().status
        }

        assertEquals(setOf(RideStatus.ONGOING), statuses.toSet())
    }

    @Test
    fun goingOfflineLaterDoesNotReopenARide() {
        val silent = tram.arrivesAt(4) - 10
        val later = tram.arrivesAt(4) + 900
        val fixes = fixes(0..later, at = tram.passenger(1, 4))

        val result = matcher.match(
            rideLog(
                fixes,
                tram.sightings(0..silent),
                later,
                offline = listOf(offline(later - 60, null)),
                isFinished = false,
            ),
        )

        assertEquals(RideStatus.VERIFIED, result.singleRide().status)
    }

    @Test
    fun twoBadLocationsDoNotSplitARide() {
        val bad = tram.leaves(3) + 10
        val fixes = fixes(0..end) { second ->
            tram.passenger(1, 6)(second).let { if (second in bad..bad + 9) it.copy(north = 200.0) else it }
        }

        val result = matcher.match(rideLog(fixes, tram.sightings(0..end), end))

        assertEquals((1..6).map { "S$it" }, result.singleRide().stopIds())
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun oneWrongReportOfALaterStopIsIgnored() {
        val wrong = (tram.leaves(2) + 10).toMillis()
        val sightings = tram.sightings(0..end).map {
            if (it.positionAtEpochMillis ==
                wrong
            ) {
                it.copy(nextStopId = "S8")
            } else {
                it
            }
        }

        val result = matcher.match(rideLog(fixes(0..end, at = tram.passenger(1, 5)), sightings, end))

        assertEquals((1..5).map { "S$it" }, result.singleRide().stopIds())
    }

    @Test
    fun aFakeLocationAtTheSameTimeDoesNotReplaceTheRealOne() {
        val real = fixes(0..end, at = tram.passenger(1, 5))
        val fake = fixes(0..end, isFake = true) { Spot(0.0, 9_000.0) }

        val results = listOf(real + fake, fake + real).map { matcher.match(rideLog(it, tram.sightings(0..end), end)) }

        results.forEach { assertEquals((1..5).map { stop -> "S$stop" }, it.singleRide().stopIds()) }
    }

    @Test
    fun emptyOrTinyLogsGiveNoRide() {
        val one = fixes(100..100) { tram.stops[1].spot }
        val logs = listOf(
            rideLog(emptyList(), emptyList(), 100),
            rideLog(one, emptyList(), 100),
            rideLog(emptyList(), tram.sightings(0..100), 100),
            rideLog(one, tram.sightings(100..100), 100),
        )

        assertTrue(logs.map(matcher::match).all { it.rides.isEmpty() && it.rejected.isEmpty() })
    }
}
