package com.proj.hslnav.core.network.catalog

import com.proj.hslnav.core.network.NetworkTransitLocation

enum class NetworkTrackedMode {
    METRO,
    FERRY,
    COMMUTER_RAIL,
    TRAM,
}

data class NetworkModeStopCatalogEntry(
    val location: NetworkTransitLocation,
    val parentStation: NetworkTransitLocation? = null,
)

data class NetworkModeStopCatalog(
    val mode: NetworkTrackedMode,
    val entries: List<NetworkModeStopCatalogEntry>,
)
