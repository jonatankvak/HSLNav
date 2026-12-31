package com.helstop.core.database.cache

import kotlinx.coroutines.flow.Flow

data class ApiCacheTimestamps(
    val modeStopCatalogUpdatedAtEpochMillis: Long?,
    val nearbyTransitFetchedAtEpochMillis: Long?,
)

interface ApiCacheMetadataStore {
    fun observeCacheTimestamps(): Flow<ApiCacheTimestamps>
}
