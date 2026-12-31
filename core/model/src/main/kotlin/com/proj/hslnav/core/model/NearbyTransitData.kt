package com.proj.hslnav.core.model

data class NearbyTransitData(
    val items: List<NearbyTransitItem>,
    val isOfflineFallback: Boolean = false,
)

/** A **Transit Location** near the searched place. */
data class NearbyTransitItem(
    val location: TransitLocation,
    val walkingDistanceMeters: Int,
)
