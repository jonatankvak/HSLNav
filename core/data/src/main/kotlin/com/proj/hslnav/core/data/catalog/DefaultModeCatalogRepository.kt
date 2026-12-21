package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.database.cache.CachedModeCatalogLocation
import com.proj.hslnav.core.database.cache.ModeCatalogApiCache
import com.proj.hslnav.core.model.CatalogMode
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeCatalog
import com.proj.hslnav.core.model.ModeCatalogSource
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.catalog.ModeCatalogRemoteSource
import com.proj.hslnav.core.network.catalog.NetworkCatalogMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal const val MODE_CATALOG_FRESH_TTL_MILLIS: Long = 30L * 24L * 60L * 60L * 1_000L

@Singleton
class DefaultModeCatalogRepository internal constructor(
    private val remoteSource: ModeCatalogRemoteSource,
    private val apiCache: ModeCatalogApiCache,
    private val bundledAssetSource: BundledModeCatalogAssetSource,
    private val clockMillis: () -> Long,
) : ModeCatalogRepository {
    @Inject
    constructor(
        remoteSource: ModeCatalogRemoteSource,
        apiCache: ModeCatalogApiCache,
        bundledAssetSource: BundledModeCatalogAssetSource,
    ) : this(
        remoteSource = remoteSource,
        apiCache = apiCache,
        bundledAssetSource = bundledAssetSource,
        clockMillis = System::currentTimeMillis,
    )

    override fun observeModeCatalogs(): Flow<List<ModeCatalog>> =
        apiCache.observeModeCatalogLocations().map { cachedByMode ->
            CatalogMode.entries.map { mode ->
                val cached = cachedByMode[mode.name].orEmpty()
                if (cached.isNotEmpty()) {
                    cached.toCachedModeCatalog(mode)
                } else {
                    bundledModeCatalog(mode)
                }
            }
        }

    override suspend fun getModeCatalog(
        mode: CatalogMode,
        forceRefresh: Boolean,
    ): Result<ModeCatalog> {
        val cached = apiCache.getModeCatalogLocations(mode.name)
        val now = clockMillis()
        if (!forceRefresh && cached.isFreshAt(now)) {
            return Result.success(cached.toCachedModeCatalog(mode))
        }

        return try {
            val remote = remoteSource.getModeCatalog(mode.toNetworkCatalogMode())
            val writeTime = clockMillis()
            val domainLocations = remote.locations.map(NetworkTransitLocation::toDomain)
            if (domainLocations.isNotEmpty()) {
                apiCache.replaceModeCatalog(
                    catalogMode = mode.name,
                    locations = domainLocations.map { it.toCachedEntry(mode, writeTime) },
                )
                Result.success(
                    ModeCatalog(
                        mode = mode,
                        locations = domainLocations,
                        updatedAtEpochMillis = writeTime,
                        source = ModeCatalogSource.REMOTE,
                    ),
                )
            } else {
                Result.success(fallbackCatalog(mode, cached))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: NetworkFailure.Configuration) {
            Result.success(bundledModeCatalog(mode))
        } catch (_: NetworkFailure) {
            Result.success(fallbackCatalog(mode, cached))
        } catch (_: IllegalArgumentException) {
            Result.success(fallbackCatalog(mode, cached))
        }
    }

    override suspend fun refreshAllModeCatalogs(forceRefresh: Boolean): Result<List<ModeCatalog>> {
        val refreshed = mutableListOf<ModeCatalog>()
        for (mode in CatalogMode.entries) {
            val catalog = getModeCatalog(mode = mode, forceRefresh = forceRefresh)
                .getOrElse { return Result.failure(it) }
            refreshed += catalog
        }
        return Result.success(refreshed)
    }

    private fun fallbackCatalog(
        mode: CatalogMode,
        cached: List<CachedModeCatalogLocation>,
    ): ModeCatalog =
        if (cached.isNotEmpty()) {
            cached.toCachedModeCatalog(mode)
        } else {
            bundledModeCatalog(mode)
        }

    private fun bundledModeCatalog(mode: CatalogMode): ModeCatalog = ModeCatalog(
        mode = mode,
        locations = bundledAssetSource.getCatalogLocations(mode),
        updatedAtEpochMillis = 0L,
        source = ModeCatalogSource.OFFLINE_FALLBACK,
    )
}

private fun List<CachedModeCatalogLocation>.isFreshAt(nowEpochMillis: Long): Boolean {
    val updatedAt = maxOfOrNull(CachedModeCatalogLocation::updatedAtEpochMillis) ?: 0L
    val ageMillis = nowEpochMillis - updatedAt
    return isNotEmpty() && updatedAt > 0L && ageMillis in 0 until MODE_CATALOG_FRESH_TTL_MILLIS
}

private fun List<CachedModeCatalogLocation>.toCachedModeCatalog(mode: CatalogMode): ModeCatalog =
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
        updatedAtEpochMillis = maxOfOrNull(CachedModeCatalogLocation::updatedAtEpochMillis) ?: 0L,
        source = ModeCatalogSource.CACHE,
    )

private fun TransitLocation.toCachedEntry(
    mode: CatalogMode,
    updatedAtEpochMillis: Long,
): CachedModeCatalogLocation = CachedModeCatalogLocation(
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
