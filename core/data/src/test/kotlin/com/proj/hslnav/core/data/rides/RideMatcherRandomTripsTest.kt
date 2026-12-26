package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.TransitMode
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/** Random trips on vehicles of different speeds, with drifting locations and missing sightings. */
class RideMatcherRandomTripsTest {
    private data class Service(
        val name: String,
        val mode: TransitMode,
        val spacing: Int,
        val metersPerSecond: Double,
        val dwellSeconds: Int,
    )

    private val services = listOf(
        Service("tram", TransitMode.TRAM, spacing = 350, metersPerSecond = 7.0, dwellSeconds = 20),
        Service("slow tram", TransitMode.TRAM, spacing = 250, metersPerSecond = 3.5, dwellSeconds = 25),
        Service("city bus", TransitMode.BUS, spacing = 300, metersPerSecond = 9.0, dwellSeconds = 8),
        Service("highway bus", TransitMode.BUS, spacing = 900, metersPerSecond = 18.0, dwellSeconds = 6),
        Service("train", TransitMode.COMMUTER_RAIL, spacing = 2_200, metersPerSecond = 28.0, dwellSeconds = 40),
        Service("ferry", TransitMode.FERRY, spacing = 2_000, metersPerSecond = 5.0, dwellSeconds = 120),
    )

    private class Trip(service: Service, val random: Random) {
        val vehicle = TestVehicle(
            stops = stopsEvery(service.spacing, count = 9),
            metersPerSecond = service.metersPerSecond,
            dwellSeconds = service.dwellSeconds,
            mode = service.mode,
        )
        val boarding = random.nextInt(0, 5)
        val exit = boarding + random.nextInt(1, 5)
        val end = vehicle.leaves(8) + 200
    }

    @Test
    fun aRideCountsExactlyItsStops() = forEachTrip { name, trip ->
        val result = trip.match(trip.vehicle.passenger(trip.boarding, trip.exit))

        assertEquals(name, 1, result.rides.size)
        assertEquals(name, (trip.boarding..trip.exit).map { "S$it" }, result.rides.single().stopIds())
        assertEquals(name, emptyList<Any>(), result.rejected)
    }

    @Test
    fun aPlayerWhoStaysAtTheStopHasNoRide() = forEachTrip { name, trip ->
        val result = trip.match { trip.vehicle.stops[trip.boarding].spot }

        assertEquals(name, emptyList<Any>(), result.rides)
        assertEquals(name, emptyList<Any>(), result.rejected)
    }

    @Test
    fun aCarThatDrivesPastTheStopHasNoRide() = forEachTrip { name, trip ->
        val passes = trip.vehicle.arrivesAt(trip.exit)
        val result = trip.match { second ->
            if (second < passes) {
                trip.vehicle.spotAt(maxOf(second, trip.vehicle.leaves(trip.boarding)))
            } else {
                Spot(trip.vehicle.stops[trip.exit].spot.east + (second - passes) * 18.0)
            }
        }

        assertEquals(name, emptyList<Any>(), result.rides)
    }

    private fun forEachTrip(check: (String, Trip) -> Unit) = services.forEach { service ->
        repeat(50) { seed -> check("${service.name}, seed $seed", Trip(service, Random(seed))) }
    }

    private fun Trip.match(player: (Int) -> Spot): RideMatches {
        val noise = random.nextDouble(3.0, 20.0)
        var drift = Spot(0.0)
        val fixes = fixes(random.nextInt(5)..end, accuracy = noise.toFloat()) { second ->
            drift = Spot(drift.east * 0.8 + jitter(noise), drift.north * 0.8 + jitter(noise))
            player(second).let { Spot(it.east + drift.east, it.north + drift.north) }
        }
        val sightings = vehicle.sightings(0..end).filter { random.nextDouble() > 0.1 }
        return RideMatcher(acceptsFakeLocations = false).match(rideLog(fixes, sightings, end))
    }

    private fun Trip.jitter(meters: Double) = random.nextDouble(-meters, meters)
}
