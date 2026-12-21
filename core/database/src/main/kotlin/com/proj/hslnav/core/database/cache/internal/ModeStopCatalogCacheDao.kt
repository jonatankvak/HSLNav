package com.proj.hslnav.core.database.cache.internal

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ModeStopCatalogCacheDao {
    @Query("SELECT * FROM mode_stop_catalog_locations ORDER BY trackedMode ASC, name ASC, locationId ASC")
    fun observeAllCatalogLocations(): Flow<List<ModeStopCatalogCacheEntity>>

    @Query(
        "SELECT * FROM mode_stop_catalog_locations " +
            "WHERE trackedMode = :trackedMode " +
            "ORDER BY name ASC, locationId ASC",
    )
    suspend fun getCatalogLocations(trackedMode: String): List<ModeStopCatalogCacheEntity>

    @Query("DELETE FROM mode_stop_catalog_locations WHERE trackedMode = :trackedMode")
    suspend fun deleteCatalogLocations(trackedMode: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatalogLocations(entries: List<ModeStopCatalogCacheEntity>)

    @Transaction
    suspend fun replaceCatalog(
        trackedMode: String,
        entries: List<ModeStopCatalogCacheEntity>,
    ) {
        deleteCatalogLocations(trackedMode)
        if (entries.isNotEmpty()) {
            insertCatalogLocations(entries)
        }
    }
}
