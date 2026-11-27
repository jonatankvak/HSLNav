package com.proj.hslnav.core.model

data class NearbyTransitData(
    val items: List<NearbyTransitItem>,
)

data class NearbyTransitItem(
    val location: TransitLocation,
    val walkingDistanceMeters: Int,
    val parentStation: TransitLocation? = null,
)
