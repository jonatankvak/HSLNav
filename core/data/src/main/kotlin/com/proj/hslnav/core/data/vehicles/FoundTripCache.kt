package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.network.vehicles.NetworkTripKey

/** Trips that Digitransit already returned. Drops the one that no vehicle nearby had for the longest time. */
internal class FoundTripCache(private val maxSize: Int) {
    private val trips = object : LinkedHashMap<NetworkTripKey, VehicleTrip>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<NetworkTripKey, VehicleTrip>): Boolean = size > maxSize
    }

    operator fun get(key: NetworkTripKey): VehicleTrip? = synchronized(trips) { trips[key] }

    operator fun set(key: NetworkTripKey, trip: VehicleTrip) {
        synchronized(trips) { trips[key] = trip }
    }
}
