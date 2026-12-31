package com.helstop.core.network.catalog

import com.helstop.core.model.TrackedMode

interface ModeStopCatalogRemoteSource {
    suspend fun getModeStopCatalog(mode: TrackedMode): NetworkModeStopCatalog
}
