package com.helstop.core.model

data class NearbyTransitData(
    val items: List<NearbyTransitItem>,
    /** The [items] were saved earlier, because current ones could not be loaded. */
    val isOfflineFallback: Boolean = false,
)

/** A **Transit Location** near the searched place. */
data class NearbyTransitItem(
    val location: TransitLocation,
    val walkingDistanceMeters: Int,
)
