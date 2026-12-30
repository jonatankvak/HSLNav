package com.proj.hslnav.core.network.vehicles

import com.proj.hslnav.core.model.VehicleTrip

interface VehicleTripRemoteSource {
    /** Returns null when the routing API has no trip matching the live vehicle's details. */
    suspend fun findTrip(key: NetworkTripKey): VehicleTrip?
}
