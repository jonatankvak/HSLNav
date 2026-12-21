package com.proj.hslnav.core.network.nearby

import com.proj.hslnav.core.network.NetworkTransitLocation

data class NetworkNearbyTransitData(
    val items: List<NetworkNearbyTransitItem>,
    val cacheable: Boolean = true,
)

data class NetworkNearbyTransitItem(
    val location: NetworkTransitLocation,
    val walkingDistanceMeters: Int,
    val parentStation: NetworkTransitLocation? = null,
)
