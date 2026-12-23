package com.proj.hslnav.core.network.vehicles

import com.proj.hslnav.core.network.NetworkTransitLocation

interface VehicleTripRemoteSource {
    /** Returns null when the routing API has no trip matching the live vehicle's details. */
    suspend fun findTrip(key: NetworkTripKey): NetworkVehicleTrip?
}

/** @property stops every stop of the trip in travel order. */
data class NetworkVehicleTrip(
    val id: String,
    val stops: List<NetworkVehicleTripStop>,
)

data class NetworkVehicleTripStop(
    val location: NetworkTransitLocation,
    val parentStation: NetworkTransitLocation?,
)
