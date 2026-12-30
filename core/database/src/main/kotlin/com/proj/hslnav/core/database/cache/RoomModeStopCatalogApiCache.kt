package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheEntity
import com.proj.hslnav.core.database.internal.decodeModesCsv
import com.proj.hslnav.core.database.internal.encodeModesCsv
import com.proj.hslnav.core.database.internal.enumValueOrNull
import com.proj.hslnav.core.database.internal.toTransitLocationKind
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomModeStopCatalogApiCache @Inject internal constructor(
    private val modeStopCatalogCacheDao: ModeStopCatalogCacheDao,
) : ModeStopCatalogApiCache {
    override fun observeModeStopCatalogs(): Flow<Map<TrackedMode, ModeStopCatalog>> =
        modeStopCatalogCacheDao.observeAllCatalogLocations().map { entities ->
            entities.groupBy(ModeStopCatalogCacheEntity::trackedMode)
                .mapNotNull { (modeName, locations) ->
                    enumValueOrNull<TrackedMode>(modeName)?.let(locations::toCatalogOrNull)
                }
                .associateBy(ModeStopCatalog::mode)
        }

    override suspend fun getModeStopCatalog(mode: TrackedMode): ModeStopCatalog? =
        modeStopCatalogCacheDao.getCatalogLocations(mode.name).toCatalogOrNull(mode)

    override suspend fun replaceModeStopCatalog(catalog: ModeStopCatalog) = modeStopCatalogCacheDao.replaceCatalog(
        trackedMode = catalog.mode.name,
        entries = catalog.locations.map { location ->
            ModeStopCatalogCacheEntity(
                trackedMode = catalog.mode.name,
                locationId = location.id,
                name = location.name,
                latitude = location.position.latitude,
                longitude = location.position.longitude,
                kind = location.kind.name,
                modesCsv = location.modes.encodeModesCsv(),
                updatedAtEpochMillis = catalog.updatedAtEpochMillis,
            )
        },
    )
}

private fun List<ModeStopCatalogCacheEntity>.toCatalogOrNull(mode: TrackedMode): ModeStopCatalog? {
    if (isEmpty()) return null
    return ModeStopCatalog(
        mode = mode,
        locations = map { it.toTransitLocation(mode) },
        updatedAtEpochMillis = maxOf(ModeStopCatalogCacheEntity::updatedAtEpochMillis),
        source = ModeStopCatalogSource.CACHE,
    )
}

private fun ModeStopCatalogCacheEntity.toTransitLocation(mode: TrackedMode) = TransitLocation(
    id = locationId,
    name = name,
    position = GeoPoint(latitude, longitude),
    kind = kind.toTransitLocationKind(),
    modes = modesCsv.decodeModesCsv().ifEmpty { setOf(mode.transitMode) },
)
