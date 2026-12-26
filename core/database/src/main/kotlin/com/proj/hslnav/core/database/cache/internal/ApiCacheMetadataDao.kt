package com.proj.hslnav.core.database.cache.internal

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ApiCacheMetadataDao {
    @Query("SELECT MAX(updatedAtEpochMillis) FROM mode_stop_catalog_locations")
    fun observeLatestModeStopCatalogUpdatedAt(): Flow<Long?>

    @Query("SELECT MAX(fetchedAtEpochMillis) FROM nearby_transit_cache_buckets")
    fun observeLatestNearbyTransitFetchedAt(): Flow<Long?>
}
