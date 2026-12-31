package com.helstop.core.database.cache

import com.helstop.core.database.cache.internal.ModeStopCatalogCacheDao
import com.helstop.core.database.cache.internal.ModeStopCatalogCacheEntity
import com.helstop.core.database.internal.decodeModesCsv
import com.helstop.core.database.internal.encodeModesCsv
import com.helstop.core.database.internal.enumValueOrNull
import com.helstop.core.database.internal.toTransitLocationKind
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.ModeStopCatalog
import com.helstop.core.model.ModeStopCatalogSource
import com.helstop.core.model.TrackedMode
import com.helstop.core.model.TransitLocation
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
