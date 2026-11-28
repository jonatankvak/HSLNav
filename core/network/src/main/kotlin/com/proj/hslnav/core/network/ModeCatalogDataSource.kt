package com.proj.hslnav.core.network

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

interface ModeCatalogDataSource {
    suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog
}
