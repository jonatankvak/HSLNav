package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.TransitMode
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/** Random journeys of two **Rides** on lines that cross, with short and long waits in between. */
class RideMatcherRandomTransfersTest {
    private data class Service(val mode: TransitMode, val spacing: Int, val speed: Double, val dwell: Int)

    private val services = listOf(
        Service(TransitMode.TRAM, spacing = 350, speed = 7.0, dwell = 20),
        Service(TransitMode.BUS, spacing = 300, speed = 9.0, dwell = 8),
        Service(TransitMode.BUS, spacing = 900, speed = 18.0, dwell = 6),
        Service(TransitMode.COMMUTER_RAIL, spacing = 2_200, speed = 28.0, dwell = 40),
    )

    private inner class Journey(seed: Int, private val losesSignal: Boolean) {
        private val random = Random(seed)
        private val service = services.random(random)
        private val nextService = services.random(random)
        private val boarding = random.nextInt(0, 4)
        private val exit = boarding + random.nextInt(1, 4)
        private val nextBoarding = random.nextInt(0, 3)
        private val nextExit = nextBoarding + random.nextInt(1, 4)
        private val first = TestVehicle(
            stops = stopsEvery(service.spacing, count = 8),
            metersPerSecond = service.speed,
            dwellSeconds = service.dwell,
            lastDwellSeconds = 200,
            mode = service.mode,
        )
        private val changesAt = first.arrivesAt(exit)
        private val nextStops = stopsEvery(nextService.spacing, count = 8, prefix = "B").map { stop ->
            stop.copy(
                spot = Spot(first.stops[exit].spot.east + 20, stop.spot.east - nextBoarding * nextService.spacing),
            )
        }
        private val second = crossing(leavesAt = changesAt + 15 + random.nextInt(0, 400))
        val end = second.leaves(nextExit) + 150
        private val noise = random.nextDouble(3.0, 15.0)
        private val lost = changesAt + random.nextInt(5, 40)
        private val gap = if (losesSignal) lost..lost + random.nextInt(65, 200) else IntRange.EMPTY
        private val fixes = drifting()
        private val sightings: List<LiveVehicle> =
            (first.sightings(0..end) + second.sightings(0..end)).filter { random.nextDouble() > 0.1 }

        val stops = listOf((boarding..exit).map { "S$it" }, (nextBoarding..nextExit).map { "B$it" })

        /** False when the signal came back too late to see the player move with the second vehicle. */
        val showsBothRides = !losesSignal ||
            (
                gap.last + 40 < second.arrivesAt(nextExit) &&
                    second.stops[nextExit].spot.north - second.spotAt(gap.last + 5).north > 200
                )

        fun matchAt(now: Int, isFinished: Boolean): RideMatches = RideMatcher(acceptsFakeLocations = false).match(
            rideLog(
                fixes = fixes.filter { it.atEpochMillis <= now.toMillis() },
                sightings = sightings.filter { it.positionAtEpochMillis <= now.toMillis() },
                endSecond = now,
                isFinished = isFinished,
            ),
        )

        private fun crossing(leavesAt: Int): TestVehicle {
            fun startingAt(second: Int) = TestVehicle(
                stops = nextStops,
                startSecond = second,
                metersPerSecond = nextService.speed,
                dwellSeconds = nextService.dwell,
                mode = nextService.mode,
                route = "55",
                number = 2,
            )
            return startingAt(leavesAt - startingAt(0).leaves(nextBoarding))
        }

        private fun drifting(): List<PlayerFix> {
            var drift = Spot(0.0)
            return fixes(0..end, accuracy = noise.toFloat()) { now ->
                drift = Spot(drift.east * 0.8 + jitter(), drift.north * 0.8 + jitter())
                val rider = if (now < changesAt + 10) {
                    first.passenger(boarding, exit)
                } else {
                    second.passenger(nextBoarding, nextExit)
                }
                rider(now).let { Spot(it.east + drift.east, it.north + drift.north) }
            }.filter { it.atEpochMillis !in gap.first.toMillis()..gap.last.toMillis() }
        }

        private fun jitter() = random.nextDouble(-noise, noise)
    }

    @Test
    fun bothRidesCountExactlyTheirStops() = forEachJourney(losesSignal = false) { name, journey ->
        val result = journey.matchAt(journey.end, isFinished = true)

        assertEquals(name, journey.stops, result.rides.map(MatchedRide::stopIds))
        assertEquals(name, emptyList<Any>(), result.rejected)
    }

    @Test
    fun losingTheSignalBetweenRidesKeepsBoth() = forEachJourney(losesSignal = true) { name, journey ->
        val result = journey.matchAt(journey.end, isFinished = true)

        if (journey.showsBothRides) {
            assertEquals(name, journey.stops, result.rides.map(MatchedRide::stopIds))
            assertEquals(name, emptyList<Any>(), result.rejected)
        }
    }

    @Test
    fun aFinishedJourneyKeepsItsResult() = forEachJourney(losesSignal = false) { name, journey ->
        val now = journey.matchAt(journey.end, isFinished = true)
        val later = journey.matchAt(journey.end + 3_600, isFinished = true)

        assertEquals(name, now, later)
    }

    @Test
    fun aVerifiedRideStaysVerifiedWhileTheJourneyGoesOn() = forEachJourney(losesSignal = false) { name, journey ->
        var verified = emptyList<List<String>>()
        (0..journey.end step 20).forEach { now ->
            val result = journey.matchAt(now, isFinished = false)
            val rides = result.rides.filter { it.status == RideStatus.VERIFIED }.map(MatchedRide::stopIds)
            assertEquals("$name at $now", verified, rides.take(verified.size))
            assertEquals("$name at $now", emptyList<Any>(), result.rejected)
            verified = rides
        }
    }

    @Test
    fun aVerifiedRideStaysVerifiedAfterASignalGap() = forEachJourney(losesSignal = true) { name, journey ->
        if (journey.showsBothRides) {
            val verified = (0..journey.end step 20).map { now ->
                journey.matchAt(now, isFinished = false).rides
                    .filter { it.status == RideStatus.VERIFIED }
                    .map(MatchedRide::stopIds)
            }
            // The second ride can be settled first, when the signal came back during it.
            verified.zipWithNext().forEach { (before, after) ->
                assertEquals(name, before, before.filter { it in after })
            }
        }
    }

    private fun forEachJourney(losesSignal: Boolean, check: (String, Journey) -> Unit) =
        repeat(JOURNEYS) { seed -> check("seed $seed", Journey(seed, losesSignal)) }

    private companion object {
        const val JOURNEYS = 300
    }
}
