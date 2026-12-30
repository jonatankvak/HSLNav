package com.proj.hslnav.core.testing.fixtures

import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop

/** Asks "Tram 4 or tram 10?". */
fun sampleVehicleQuestion(): VehicleQuestion = VehicleQuestion(
    MatchedRide(
        status = RideStatus.ONGOING,
        options = listOf(
            sampleTramRide(route = "4", exitStop = rautatientoriStation()),
            sampleTramRide(route = "10", exitStop = kamppiStation()),
        ),
    ),
)

private fun sampleTramRide(route: String, exitStop: TransitLocation): Ride = Ride(
    vehicle = RideVehicle(
        id = LiveVehicleId(operatorId = 40, vehicleNumber = route.toInt()),
        mode = TransitMode.TRAM,
        routeId = "HSL:$route",
        routeName = route,
        directionId = 0,
        tripId = null,
        serviceDate = null,
    ),
    stops = listOf(lasipalatsiStop(), exitStop).mapIndexed { index, stop ->
        RideStop(VehicleTripStop(stop, parentStation = null), visitedAtEpochMillis = 12_000L + index * 60_000L)
    },
)
