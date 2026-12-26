package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * **Live Vehicles** from HSL's feed. Each collector has its own connection, which is open only while
 * it collects. A lost connection is reported and retried until it returns, so these flows never fail
 * because of the network.
 */
interface LiveVehicleRepository {
    /**
     * Vehicles near the latest player position, using a 400 m admit radius and 600 m exit radius
     * hysteresis (300 m search radius plus 100 m admit / 300 m exit margin) to prevent boundary
     * churn. Ride matching must apply its own tighter distance checks on the emitted vehicles.
     * Connects once the first position arrives. Uses a lot of data, about 100 MB an hour on an
     * evening in central Helsinki, so switch to [observeVehicle] when only one vehicle matters.
     *
     * @param followedVehicles vehicles to include wherever they are.
     */
    fun observeNearbyVehicles(
        playerPositions: Flow<GeoPoint>,
        followedVehicles: Flow<Set<LiveVehicleId>> = flowOf(emptySet()),
    ): Flow<LiveVehicles>

    /** Follows one vehicle anywhere in the network. */
    fun observeVehicle(id: LiveVehicleId): Flow<LiveVehicles>
}
