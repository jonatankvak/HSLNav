package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.HslNavDatabaseProvider
import com.proj.hslnav.core.database.cache.internal.ModeCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.ModeCatalogCacheEntity
import com.proj.hslnav.core.database.internal.decodeModesCsv
import com.proj.hslnav.core.database.internal.encodeModesCsv
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomModeCatalogApiCache internal constructor(
    private val modeCatalogCacheDao: ModeCatalogCacheDao,
) : ModeCatalogApiCache {
    @Inject
    constructor(databaseProvider: HslNavDatabaseProvider) : this(databaseProvider.modeCatalogCacheDao())

    override fun observeModeCatalogLocations(): Flow<Map<String, List<CachedModeCatalogLocation>>> =
        modeCatalogCacheDao.observeAllCatalogLocations().map { entities ->
            entities
                .map(ModeCatalogCacheEntity::toCachedModeCatalogLocation)
                .groupBy(CachedModeCatalogLocation::catalogMode)
        }

    override suspend fun getModeCatalogLocations(catalogMode: String): List<CachedModeCatalogLocation> =
        modeCatalogCacheDao.getCatalogLocations(catalogMode)
            .map(ModeCatalogCacheEntity::toCachedModeCatalogLocation)

    override suspend fun replaceModeCatalog(
        catalogMode: String,
        locations: List<CachedModeCatalogLocation>,
    ) {
        val entities = locations.map { location ->
            ModeCatalogCacheEntity(
                catalogMode = catalogMode,
                locationId = location.locationId,
                name = location.name,
                latitude = location.latitude,
                longitude = location.longitude,
                kind = location.kind,
                modesCsv = location.modes.encodeModesCsv(),
                updatedAtEpochMillis = location.updatedAtEpochMillis,
            )
        }
        modeCatalogCacheDao.replaceCatalog(catalogMode, entities)
    }
}

internal fun ModeCatalogCacheEntity.toCachedModeCatalogLocation(): CachedModeCatalogLocation =
    CachedModeCatalogLocation(
        catalogMode = catalogMode,
        locationId = locationId,
        name = name,
        latitude = latitude,
        longitude = longitude,
        kind = kind,
        modes = modesCsv.decodeModesCsv(),
        updatedAtEpochMillis = updatedAtEpochMillis,
    )
