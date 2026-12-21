package com.proj.hslnav.core.network.nearby

interface NearbyTransitRemoteSource {
    suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean = false,
    ): NetworkNearbyTransitData
}
