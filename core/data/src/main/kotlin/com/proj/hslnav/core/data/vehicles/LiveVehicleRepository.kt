package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import kotlinx.coroutines.flow.Flow

/**
 * **Live Vehicles** from HSL's feed. Each collector has its own connection, which is open only while
 * it collects. A lost connection is reported and retried until it returns, so these flows never fail
 * because of the network.
 */
interface LiveVehicleRepository {
    /**
     * Every vehicle within about 300 m of the latest player position, and some just outside it.
     * Connects once the first position arrives. Uses roughly 5 to 100 MB of data an hour, so switch
     * to [observeVehicle] when only one vehicle matters.
     */
    fun observeNearbyVehicles(playerPositions: Flow<GeoPoint>): Flow<LiveVehicles>

    /** Follows one vehicle anywhere in the network. */
    fun observeVehicle(id: LiveVehicleId): Flow<LiveVehicles>
}
