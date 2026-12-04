package com.proj.hslnav.core.model

data class NearbyTransitData(
    val items: List<NearbyTransitItem>,
    val isOfflineFallback: Boolean = false,
)

data class NearbyTransitItem(
    val location: TransitLocation,
    val walkingDistanceMeters: Int,
    val parentStation: TransitLocation? = null,
)
