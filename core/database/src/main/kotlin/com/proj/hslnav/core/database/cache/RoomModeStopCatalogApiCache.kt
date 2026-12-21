package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.HslNavDatabaseProvider
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheEntity
import com.proj.hslnav.core.database.internal.decodeModesCsv
import com.proj.hslnav.core.database.internal.encodeModesCsv
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomModeStopCatalogApiCache internal constructor(
    private val modeStopCatalogCacheDao: ModeStopCatalogCacheDao,
) : ModeStopCatalogApiCache {
    @Inject
    constructor(databaseProvider: HslNavDatabaseProvider) : this(databaseProvider.modeStopCatalogCacheDao())

    override fun observeModeStopCatalogLocations(): Flow<Map<String, List<CachedModeStopCatalogLocation>>> =
        modeStopCatalogCacheDao.observeAllCatalogLocations().map { entities ->
            entities
                .map(ModeStopCatalogCacheEntity::toCachedModeStopCatalogLocation)
                .groupBy(CachedModeStopCatalogLocation::trackedMode)
        }

    override suspend fun getModeStopCatalogLocations(trackedMode: String): List<CachedModeStopCatalogLocation> =
        modeStopCatalogCacheDao.getCatalogLocations(trackedMode)
            .map(ModeStopCatalogCacheEntity::toCachedModeStopCatalogLocation)

    override suspend fun replaceModeStopCatalog(
        trackedMode: String,
        locations: List<CachedModeStopCatalogLocation>,
    ) {
        val entities = locations.map { location ->
            ModeStopCatalogCacheEntity(
                trackedMode = trackedMode,
                locationId = location.locationId,
                name = location.name,
                latitude = location.latitude,
                longitude = location.longitude,
                kind = location.kind,
                modesCsv = location.modes.encodeModesCsv(),
                updatedAtEpochMillis = location.updatedAtEpochMillis,
            )
        }
        modeStopCatalogCacheDao.replaceCatalog(trackedMode, entities)
    }
}

internal fun ModeStopCatalogCacheEntity.toCachedModeStopCatalogLocation(): CachedModeStopCatalogLocation =
    CachedModeStopCatalogLocation(
        trackedMode = trackedMode,
        locationId = locationId,
        name = name,
        latitude = latitude,
        longitude = longitude,
        kind = kind,
        modes = modesCsv.decodeModesCsv(),
        updatedAtEpochMillis = updatedAtEpochMillis,
    )
