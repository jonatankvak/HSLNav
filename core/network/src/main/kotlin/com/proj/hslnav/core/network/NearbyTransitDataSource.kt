package com.proj.hslnav.core.network

interface NearbyTransitDataSource {
    suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean = false,
    ): NetworkNearbyTransitData
}
