package com.helstop.core.testing.fixtures

import com.helstop.core.data.ongoing.VehicleQuestion
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.Ride
import com.helstop.core.model.RideStatus
import com.helstop.core.model.RideStop
import com.helstop.core.model.RideVehicle
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehicleTripStop

/** Asks "Which tram are you on?", with tram 4 and tram 10 as the choices. */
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
