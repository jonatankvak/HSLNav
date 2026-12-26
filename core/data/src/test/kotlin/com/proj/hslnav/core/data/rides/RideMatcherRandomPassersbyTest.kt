package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.TransitMode
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * People who travel along a line without boarding. A few of them match by chance, such as a cyclist
 * who turns off right at a **Stop**, so the tests limit how many.
 */
class RideMatcherRandomPassersbyTest {
    private data class Service(val mode: TransitMode, val spacing: Int, val speed: Double)

    private val services = listOf(
        Service(TransitMode.TRAM, spacing = 350, speed = 7.0),
        Service(TransitMode.BUS, spacing = 450, speed = 9.0),
        Service(TransitMode.METRO, spacing = 900, speed = 17.0),
        Service(TransitMode.COMMUTER_RAIL, spacing = 2_000, speed = 25.0),
    )

    @Test
    fun walkersGetNoRide() = assertRidesAtMost(0, speeds = 1.0..2.0)

    @Test
    fun joggersGetNoRide() = assertRidesAtMost(1, speeds = 2.2..4.0)

    @Test
    fun cyclistsRarelyGetARide() = assertRidesAtMost(6, speeds = 4.5..7.5)

    @Test
    fun driversGetNoRide() = assertRidesAtMost(1, speeds = 8.0..20.0)

    private fun assertRidesAtMost(limit: Int, speeds: ClosedRange<Double>) = listOf(
        false,
        true,
    ).forEach { losesSignal ->
        val withRide = (0 until PEOPLE).filter { seed -> passBy(Random(seed), speeds, losesSignal).rides.isNotEmpty() }

        assertTrue("loses signal: $losesSignal, seeds with a ride: $withRide", withRide.size <= limit)
    }

    private fun passBy(random: Random, speeds: ClosedRange<Double>, losesSignal: Boolean): RideMatches {
        val service = services.random(random)
        val line = stopsEvery(service.spacing, count = 9)
        val headway = random.nextInt(120, 420)
        val vehicles = (-3..8).map { index ->
            TestVehicle(
                stops = line,
                startSecond = 60 + index * headway,
                metersPerSecond = service.speed,
                dwellSeconds = random.nextInt(8, 25),
                mode = service.mode,
                number = index + 10,
            )
        }
        val speed = random.nextDouble(speeds.start, speeds.endInclusive)
        val start = Spot(random.nextDouble(-300.0, service.spacing * 2.0), random.nextDouble(-25.0, 25.0))
        val turnsAt = if (random.nextBoolean()) random.nextInt(100, 900) else END
        val noise = random.nextDouble(3.0, 20.0)
        val lost = random.nextInt(100, 800)
        val gap = if (losesSignal) lost..lost + random.nextInt(15, 250) else IntRange.EMPTY
        val fixes = fixes(0..END, accuracy = noise.toFloat()) { second ->
            Spot(
                east = start.east + minOf(second, turnsAt) * speed + random.nextDouble(-noise, noise),
                north = start.north + (second - turnsAt).coerceAtLeast(0) * speed + random.nextDouble(-noise, noise),
            )
        }.filter { it.atEpochMillis !in gap.first.toMillis()..gap.last.toMillis() }
        return RideMatcher(acceptsFakeLocations = false)
            .match(rideLog(fixes, vehicles.flatMap { it.sightings(0..END) }, END))
    }

    private companion object {
        const val PEOPLE = 200
        const val END = 1_000
    }
}
