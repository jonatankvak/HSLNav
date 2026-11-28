package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.database.DatabaseModeCatalogLocation
import com.proj.hslnav.core.database.ModeCatalogLocalDataSource
import com.proj.hslnav.core.model.CatalogMode
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeCatalog
import com.proj.hslnav.core.model.ModeCatalogSource
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.ModeCatalogDataSource
import com.proj.hslnav.core.network.NetworkCatalogMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultModeCatalogRepository internal constructor(
    private val remoteDataSource: ModeCatalogDataSource,
    private val localDataSource: ModeCatalogLocalDataSource,
    private val offlineLoader: OfflineModeCatalogLoader,
    private val clockMillis: () -> Long,
) : ModeCatalogRepository {
    @Inject
    constructor(
        remoteDataSource: ModeCatalogDataSource,
        localDataSource: ModeCatalogLocalDataSource,
        offlineLoader: OfflineModeCatalogLoader,
    ) : this(
        remoteDataSource = remoteDataSource,
        localDataSource = localDataSource,
        offlineLoader = offlineLoader,
        clockMillis = System::currentTimeMillis,
    )

    override fun observeModeCatalogs(): Flow<List<ModeCatalog>> =
        localDataSource.observeModeCatalogLocations().map { cachedByMode ->
            CatalogMode.entries.map { mode ->
                val cached = cachedByMode[mode.name].orEmpty()
                if (cached.isNotEmpty()) {
                    cached.toCachedModeCatalog(mode)
                } else {
                    offlineModeCatalog(mode)
                }
            }
        }

    override suspend fun getModeCatalog(
        mode: CatalogMode,
        forceRefresh: Boolean,
    ): Result<ModeCatalog> {
        val cached = localDataSource.getModeCatalogLocations(mode.name)
        if (!forceRefresh && cached.isNotEmpty()) {
            return Result.success(cached.toCachedModeCatalog(mode))
        }

        return try {
            val remote = remoteDataSource.getModeCatalog(mode.toNetworkCatalogMode())
            val now = clockMillis()
            val domainLocations = remote.locations.map(NetworkTransitLocation::toDomain)
            if (domainLocations.isNotEmpty()) {
                localDataSource.replaceModeCatalog(
                    catalogMode = mode.name,
                    locations = domainLocations.map { it.toDatabaseEntry(mode, now) },
                )
                Result.success(
                    ModeCatalog(
                        mode = mode,
                        locations = domainLocations,
                        updatedAtEpochMillis = now,
                        source = ModeCatalogSource.REMOTE,
                    ),
                )
            } else {
                Result.success(fallbackCatalog(mode, cached))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: NetworkFailure) {
            Result.success(fallbackCatalog(mode, cached))
        } catch (_: IllegalArgumentException) {
            Result.success(fallbackCatalog(mode, cached))
        }
    }

    override suspend fun refreshAllModeCatalogs(): Result<List<ModeCatalog>> {
        val refreshed = mutableListOf<ModeCatalog>()
        for (mode in CatalogMode.entries) {
            val catalog = getModeCatalog(mode = mode, forceRefresh = true)
                .getOrElse { return Result.failure(it) }
            refreshed += catalog
        }
        return Result.success(refreshed)
    }

    private fun fallbackCatalog(
        mode: CatalogMode,
        cached: List<DatabaseModeCatalogLocation>,
    ): ModeCatalog =
        if (cached.isNotEmpty()) {
            cached.toCachedModeCatalog(mode)
        } else {
            offlineModeCatalog(mode)
        }

    private fun offlineModeCatalog(mode: CatalogMode): ModeCatalog = ModeCatalog(
        mode = mode,
        locations = offlineLoader.getCatalogLocations(mode),
        updatedAtEpochMillis = 0L,
        source = ModeCatalogSource.OFFLINE_FALLBACK,
    )
}

private fun List<DatabaseModeCatalogLocation>.toCachedModeCatalog(mode: CatalogMode): ModeCatalog =
    ModeCatalog(
        mode = mode,
        locations = map { entry ->
            TransitLocation(
                id = entry.locationId,
                name = entry.name,
                position = GeoPoint(entry.latitude, entry.longitude),
                kind = entry.kind.toTransitLocationKind(),
                modes = entry.modes.mapNotNullTo(linkedSetOf(), String::toTransitModeOrNull)
                    .ifEmpty { linkedSetOf(mode.transitMode) },
            )
        },
        updatedAtEpochMillis = maxOfOrNull(DatabaseModeCatalogLocation::updatedAtEpochMillis) ?: 0L,
        source = ModeCatalogSource.CACHE,
    )

private fun TransitLocation.toDatabaseEntry(
    mode: CatalogMode,
    updatedAtEpochMillis: Long,
): DatabaseModeCatalogLocation = DatabaseModeCatalogLocation(
    catalogMode = mode.name,
    locationId = id,
    name = name,
    latitude = position.latitude,
    longitude = position.longitude,
    kind = kind.name,
    modes = modes.mapTo(linkedSetOf(), TransitMode::name),
    updatedAtEpochMillis = updatedAtEpochMillis,
)

private fun CatalogMode.toNetworkCatalogMode(): NetworkCatalogMode = when (this) {
    CatalogMode.METRO -> NetworkCatalogMode.METRO
    CatalogMode.FERRY -> NetworkCatalogMode.FERRY
    CatalogMode.COMMUTER_RAIL -> NetworkCatalogMode.COMMUTER_RAIL
    CatalogMode.TRAM -> NetworkCatalogMode.TRAM
}

private fun NetworkTransitLocation.toDomain(): TransitLocation = TransitLocation(
    id = id,
    name = name,
    position = GeoPoint(latitude, longitude),
    kind = when (kind) {
        NetworkTransitLocationKind.STOP -> TransitLocationKind.STOP
        NetworkTransitLocationKind.STATION -> TransitLocationKind.STATION
    },
    modes = modes.mapTo(linkedSetOf()) { mode ->
        when (mode) {
            NetworkTransitMode.BUS -> TransitMode.BUS
            NetworkTransitMode.TRAM -> TransitMode.TRAM
            NetworkTransitMode.SUBWAY -> TransitMode.METRO
            NetworkTransitMode.RAIL -> TransitMode.TRAIN
            NetworkTransitMode.FERRY -> TransitMode.FERRY
            NetworkTransitMode.OTHER -> TransitMode.OTHER
        }
    },
)

private fun String.toTransitLocationKind(): TransitLocationKind = when (this) {
    TransitLocationKind.STATION.name -> TransitLocationKind.STATION
    else -> TransitLocationKind.STOP
}

private fun String.toTransitModeOrNull(): TransitMode? =
    TransitMode.entries.firstOrNull { it.name == this }
