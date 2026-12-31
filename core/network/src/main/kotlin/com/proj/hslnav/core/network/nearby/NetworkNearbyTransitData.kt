package com.proj.hslnav.core.network.nearby

import com.proj.hslnav.core.model.TransitLocation

/** One **Stop** or **Station** near the searched place, before **Station Grouping**. */
data class NetworkNearbyTransitEntry(
    val location: TransitLocation,
    val walkingDistanceMeters: Int,
    val parentStation: TransitLocation? = null,
)

/** @property cacheable false when unusable entries were left out, so the response is incomplete. */
data class NetworkNearbyTransitData(
    val entries: List<NetworkNearbyTransitEntry>,
    val cacheable: Boolean = true,
)
