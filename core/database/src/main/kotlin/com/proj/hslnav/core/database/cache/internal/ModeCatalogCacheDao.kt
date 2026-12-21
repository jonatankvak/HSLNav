package com.proj.hslnav.core.database.cache.internal

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ModeCatalogCacheDao {
    @Query("SELECT * FROM mode_catalog_locations ORDER BY catalogMode ASC, name ASC, locationId ASC")
    fun observeAllCatalogLocations(): Flow<List<ModeCatalogCacheEntity>>

    @Query("SELECT * FROM mode_catalog_locations WHERE catalogMode = :catalogMode ORDER BY name ASC, locationId ASC")
    suspend fun getCatalogLocations(catalogMode: String): List<ModeCatalogCacheEntity>

    @Query("DELETE FROM mode_catalog_locations WHERE catalogMode = :catalogMode")
    suspend fun deleteCatalogLocations(catalogMode: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatalogLocations(entries: List<ModeCatalogCacheEntity>)

    @Transaction
    suspend fun replaceCatalog(
        catalogMode: String,
        entries: List<ModeCatalogCacheEntity>,
    ) {
        deleteCatalogLocations(catalogMode)
        if (entries.isNotEmpty()) {
            insertCatalogLocations(entries)
        }
    }
}
