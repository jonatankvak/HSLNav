package com.proj.hslnav.core.database

import com.proj.hslnav.core.database.internal.ModeCatalogDao
import com.proj.hslnav.core.database.internal.ModeCatalogLocationEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomModeCatalogLocalDataSource internal constructor(
    private val modeCatalogDao: ModeCatalogDao,
) : ModeCatalogLocalDataSource {
    @Inject
    constructor(localDatabase: HslNavLocalDatabase) : this(localDatabase.modeCatalogDao())

    override fun observeModeCatalogLocations(): Flow<Map<String, List<DatabaseModeCatalogLocation>>> =
        modeCatalogDao.observeAllCatalogLocations().map { entities ->
            entities
                .map(ModeCatalogLocationEntity::toDatabaseModeCatalogLocation)
                .groupBy(DatabaseModeCatalogLocation::catalogMode)
        }

    override suspend fun getModeCatalogLocations(catalogMode: String): List<DatabaseModeCatalogLocation> =
        modeCatalogDao.getCatalogLocations(catalogMode)
            .map(ModeCatalogLocationEntity::toDatabaseModeCatalogLocation)

    override suspend fun replaceModeCatalog(
        catalogMode: String,
        locations: List<DatabaseModeCatalogLocation>,
    ) {
        val entities = locations.map { location ->
            ModeCatalogLocationEntity(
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
        modeCatalogDao.replaceCatalog(catalogMode, entities)
    }
}

internal fun ModeCatalogLocationEntity.toDatabaseModeCatalogLocation(): DatabaseModeCatalogLocation =
    DatabaseModeCatalogLocation(
        catalogMode = catalogMode,
        locationId = locationId,
        name = name,
        latitude = latitude,
        longitude = longitude,
        kind = kind,
        modes = modesCsv.decodeModesCsv(),
        updatedAtEpochMillis = updatedAtEpochMillis,
    )
