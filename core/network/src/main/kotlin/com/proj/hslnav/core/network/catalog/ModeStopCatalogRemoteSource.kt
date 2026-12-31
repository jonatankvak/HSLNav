package com.proj.hslnav.core.network.catalog

import com.proj.hslnav.core.model.TrackedMode

interface ModeStopCatalogRemoteSource {
    suspend fun getModeStopCatalog(mode: TrackedMode): NetworkModeStopCatalog
}
