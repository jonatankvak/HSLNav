package com.proj.hslnav.core.network.catalog

import com.proj.hslnav.core.network.NetworkTransitLocation

enum class NetworkCatalogMode {
    METRO,
    FERRY,
    COMMUTER_RAIL,
    TRAM,
}

data class NetworkModeCatalog(
    val mode: NetworkCatalogMode,
    val locations: List<NetworkTransitLocation>,
)
