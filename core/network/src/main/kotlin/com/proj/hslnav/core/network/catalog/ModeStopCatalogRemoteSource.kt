package com.proj.hslnav.core.network.catalog

interface ModeStopCatalogRemoteSource {
    suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog
}
