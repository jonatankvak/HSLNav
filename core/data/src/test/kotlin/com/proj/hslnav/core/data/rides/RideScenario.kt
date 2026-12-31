package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.LocalDate
import kotlin.math.cos

private const val METERS_PER_DEGREE = 111_195.0
private const val ORIGIN_LATITUDE = 60.17
private const val ORIGIN_LONGITUDE = 24.94

/** Meters east and north of an origin in Helsinki. */
internal data class Spot(val east: Double, val north: Double = 0.0) {
    fun toGeoPoint() = GeoPoint(
        latitude = ORIGIN_LATITUDE + north / METERS_PER_DEGREE,
        longitude = ORIGIN_LONGITUDE + east / (METERS_PER_DEGREE * cos(Math.toRadians(ORIGIN_LATITUDE))),
    )
}

/** @property station the **Station** it is a platform of. */
internal data class TestStop(val id: String, val spot: Spot, val station: String? = null)

/** Stops named after the line, [spacing] meters apart along a straight street. */
internal fun stopsEvery(spacing: Int, count: Int, prefix: String = "S", north: Double = 0.0): List<TestStop> =
    List(count) { TestStop("$prefix$it", Spot(it * spacing.toDouble(), north)) }

/** A vehicle that arrives at its first stop at [startSecond] and waits [dwellSeconds] at each one. */
internal class TestVehicle(
    val stops: List<TestStop>,
    private val startSecond: Int = 60,
    private val metersPerSecond: Double = 10.0,
    private val dwellSeconds: Int = 20,
    private val lastDwellSeconds: Int = dwellSeconds,
    private val mode: TransitMode = TransitMode.TRAM,
    private val route: String = "4",
    number: Int = 1,
    private val knowsTrip: Boolean = true,
    private val reportsStops: Boolean = true,
    /** How far along the way to the next stop it is after a share of the time. */
    private val pace: (Double) -> Double = { it },
) {
    val id = LiveVehicleId(operatorId = 40, vehicleNumber = number)

    private val trip = VehicleTrip(
        id = "HSL:trip-$route-$startSecond",
        serviceDate = LocalDate.of(2026, 12, 26),
        stops = stops.map { stop ->
            VehicleTripStop(
                location = location(stop.id, stop.spot, TransitLocationKind.STOP),
                parentStation = stop.station?.let { location(it, stop.spot, TransitLocationKind.STATION) },
            )
        },
    )

    private fun location(id: String, spot: Spot, kind: TransitLocationKind) =
        TransitLocation(id = id, name = id, position = spot.toGeoPoint(), kind = kind, modes = setOf(mode))

    private val arrivals: List<Int> = stops.zipWithNext().runningFold(startSecond) { arrival, (from, to) ->
        arrival + dwellSeconds + (distance(from.spot, to.spot) / metersPerSecond).toInt()
    }

    fun arrivesAt(stop: Int): Int = arrivals[stop]

    fun leaves(stop: Int): Int =
        arrivals[stop] + if (stop == stops.lastIndex) lastDwellSeconds else dwellSeconds

    fun spotAt(second: Int): Spot {
        val last = arrivals.indexOfLast { it <= second }
        return when {
            last < 0 -> stops.first().spot.let { it.copy(east = it.east - (startSecond - second) * metersPerSecond) }
            last == stops.lastIndex || second <= leaves(last) -> stops[last].spot
            else -> {
                val share = (second - leaves(last)).toDouble() / (arrivals[last + 1] - leaves(last))
                between(stops[last].spot, stops[last + 1].spot, pace(share))
            }
        }
    }

    /** One report a second, like the real feed. It ends with the trip. */
    fun sightings(seconds: IntRange): List<LiveVehicle> = seconds
        .filter { it <= leaves(stops.lastIndex) }
        .map { second ->
            val last = arrivals.indexOfLast { it <= second }
            val isAtStop = last >= 0 && second <= leaves(last)
            LiveVehicle(
                id = id,
                mode = mode,
                routeId = "HSL:$route",
                routeName = route,
                directionId = 0,
                position = spotAt(second).toGeoPoint(),
                positionSource = VehiclePositionSource.GPS,
                positionAtEpochMillis = second.toMillis(),
                currentStopId = stops.getOrNull(last)?.id?.takeIf { isAtStop && reportsStops },
                nextStopId = stops.getOrNull(last + 1)?.id,
                trip = trip.takeIf { knowsTrip },
            )
        }
}

/** Waits at a red light halfway between two stops. */
internal val withRedLight: (Double) -> Double = { share ->
    when {
        share < 0.35 -> share / 0.35 * 0.5
        share < 0.65 -> 0.5
        else -> 0.5 + (share - 0.65) / 0.35 * 0.5
    }
}

/** Fixes every five seconds, like the app asks for. */
internal fun fixes(
    seconds: IntRange,
    accuracy: Float = 10f,
    isFake: Boolean = false,
    every: Int = 5,
    at: (Int) -> Spot,
) =
    (seconds step every).map { PlayerFix(at(it).toGeoPoint(), accuracy, it.toMillis(), isFake) }

/** Waits at the boarding stop, rides, and stays at the exit stop. */
internal fun TestVehicle.passenger(boarding: Int, exit: Int): (Int) -> Spot = { second ->
    when {
        second < leaves(boarding) -> stops[boarding].spot
        second < arrivesAt(exit) + 5 -> spotAt(second)
        else -> stops[exit].spot
    }
}

internal fun TestVehicle.withPositionsOf(other: TestVehicle, seconds: IntRange): List<LiveVehicle> =
    sightings(seconds).map { sighting ->
        val second = ((sighting.positionAtEpochMillis - 0.toMillis()) / 1_000).toInt()
        sighting.copy(position = other.spotAt(second).toGeoPoint())
    }

internal fun rideLog(
    fixes: List<PlayerFix>,
    sightings: List<LiveVehicle>,
    endSecond: Int,
    offline: List<OfflinePeriod> = emptyList(),
    isFinished: Boolean = true,
) = RideLog(fixes, sightings, offline, endSecond.toMillis(), isFinished)

/** Matches without anything that only a real log can tell. */
internal fun rideMatches(vararg rides: MatchedRide) = RideMatches(
    rides = rides.toList(),
    rejected = emptyList(),
    vehiclesToFollow = emptySet(),
    ongoingVehicles = emptyMap(),
    lastFastTravelAtEpochMillis = null,
)

internal fun offline(from: Int, to: Int?) = OfflinePeriod(from.toMillis(), to?.toMillis())

internal fun Int.toMillis(): Long = 1_700_000_000_000L + this * 1_000L

internal fun between(from: Spot, to: Spot, share: Double) =
    Spot(from.east + (to.east - from.east) * share, from.north + (to.north - from.north) * share)

private fun distance(from: Spot, to: Spot) = kotlin.math.hypot(to.east - from.east, to.north - from.north)
