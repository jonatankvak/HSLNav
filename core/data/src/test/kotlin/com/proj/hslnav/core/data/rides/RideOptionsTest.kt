package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop
import org.junit.Assert.assertEquals
import org.junit.Test

class RideOptionsTest {
    private val stops = stopsEvery(spacing = 400, count = 6)

    @Test
    fun twoStretchesWithOneVehicleAreNotAChoice() {
        val closeAllTheTime = candidate(tram = 7, onBoard = 140..270, 1 to 145)
        val firstStretch = candidate(tram = 4, onBoard = 146..200, 1 to 146)
        val secondStretch = candidate(tram = 4, onBoard = 250..270, 2 to 250)

        val ride = listOf(secondStretch, firstStretch, closeAllTheTime).toMatchedRides().single()

        assertEquals(setOf(firstStretch.ride, closeAllTheTime.ride), ride.options.toSet())
    }

    /** @param visits the stop and the second when the vehicle reached it. */
    private fun candidate(tram: Int, onBoard: IntRange, vararg visits: Pair<Int, Int>) = RideCandidate.Accepted(
        ride = Ride(
            vehicle = RideVehicle(LiveVehicleId(40, tram), TransitMode.TRAM, "HSL:$tram", "$tram", 0, null, null),
            stops = visits.map { (stop, second) ->
                RideStop(VehicleTripStop(location(stops[stop]), null), second.toMillis())
            },
        ),
        status = RideStatus.ONGOING,
        window = onBoard.first.toMillis()..onBoard.last.toMillis(),
        onBoard = onBoard.first.toMillis()..onBoard.last.toMillis(),
        mismatch = 0.0,
    )

    private fun location(stop: TestStop) = TransitLocation(
        id = stop.id,
        name = stop.id,
        position = stop.spot.toGeoPoint(),
        kind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.TRAM),
    )
}
