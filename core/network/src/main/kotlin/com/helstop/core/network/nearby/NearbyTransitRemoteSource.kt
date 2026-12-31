package com.helstop.core.network.nearby

interface NearbyTransitRemoteSource {
    suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
    ): NetworkNearbyTransitData
}
