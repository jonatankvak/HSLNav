package com.proj.hslnav.core.database.cache

import kotlinx.coroutines.flow.Flow

interface ModeStopCatalogApiCache {
    fun observeModeStopCatalogLocations(): Flow<Map<String, List<CachedModeStopCatalogLocation>>>

    suspend fun getModeStopCatalogLocations(trackedMode: String): List<CachedModeStopCatalogLocation>

    suspend fun replaceModeStopCatalog(
        trackedMode: String,
        locations: List<CachedModeStopCatalogLocation>,
    )
}
