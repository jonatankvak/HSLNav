package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.data.toDomain
import com.proj.hslnav.core.data.toTransitLocationKind
import com.proj.hslnav.core.data.toTransitModeOrNull
import com.proj.hslnav.core.database.cache.CachedModeStopCatalogLocation
import com.proj.hslnav.core.database.cache.ModeStopCatalogApiCache
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.groupByStation
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.catalog.ModeStopCatalogRemoteSource
import com.proj.hslnav.core.network.catalog.NetworkModeStopCatalogEntry
import com.proj.hslnav.core.network.catalog.NetworkTrackedMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal const val MODE_STOP_CATALOG_FRESH_TTL_MILLIS: Long = 30L * 24L * 60L * 60L * 1_000L

@Singleton
class DefaultModeStopCatalogRepository internal constructor(
    private val remoteSource: ModeStopCatalogRemoteSource,
    private val apiCache: ModeStopCatalogApiCache,
    private val bundledAssetSource: BundledModeStopCatalogAssetSource,
    private val clockMillis: () -> Long,
) : ModeStopCatalogRepository {
    @Inject
    constructor(
        remoteSource: ModeStopCatalogRemoteSource,
        apiCache: ModeStopCatalogApiCache,
        bundledAssetSource: BundledModeStopCatalogAssetSource,
    ) : this(
        remoteSource = remoteSource,
        apiCache = apiCache,
        bundledAssetSource = bundledAssetSource,
        clockMillis = System::currentTimeMillis,
    )

    override fun observeModeStopCatalogs(): Flow<List<ModeStopCatalog>> =
        apiCache.observeModeStopCatalogLocations().map { cachedByMode ->
            TrackedMode.entries.map { mode ->
                val cached = cachedByMode[mode.name].orEmpty()
                if (cached.isNotEmpty()) {
                    cached.toCachedModeStopCatalog(mode)
                } else {
                    bundledModeStopCatalog(mode)
                }
            }
        }

    override suspend fun getModeStopCatalog(
        mode: TrackedMode,
        forceRefresh: Boolean,
    ): Result<ModeStopCatalog> {
        val cached = apiCache.getModeStopCatalogLocations(mode.name)
        val now = clockMillis()
        if (!forceRefresh && cached.isFreshAt(now)) {
            return Result.success(cached.toCachedModeStopCatalog(mode))
        }

        return try {
            val remote = remoteSource.getModeStopCatalog(mode.toNetworkTrackedMode())
            val writeTime = clockMillis()
            val domainLocations = remote.entries.toGroupedTransitLocations()
            if (domainLocations.isNotEmpty()) {
                apiCache.replaceModeStopCatalog(
                    trackedMode = mode.name,
                    locations = domainLocations.map { it.toCachedEntry(mode, writeTime) },
                )
                Result.success(
                    ModeStopCatalog(
                        mode = mode,
                        locations = domainLocations,
                        updatedAtEpochMillis = writeTime,
                        source = ModeStopCatalogSource.REMOTE,
                    ),
                )
            } else {
                Result.success(fallbackCatalog(mode, cached))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: NetworkFailure.Configuration) {
            Result.success(bundledModeStopCatalog(mode))
        } catch (_: NetworkFailure) {
            Result.success(fallbackCatalog(mode, cached))
        } catch (_: IllegalArgumentException) {
            Result.success(fallbackCatalog(mode, cached))
        }
    }

    override suspend fun refreshAllModeStopCatalogs(forceRefresh: Boolean): Result<List<ModeStopCatalog>> {
        val refreshed = mutableListOf<ModeStopCatalog>()
        for (mode in TrackedMode.entries) {
            val catalog = getModeStopCatalog(mode = mode, forceRefresh = forceRefresh)
                .getOrElse { return Result.failure(it) }
            refreshed += catalog
        }
        return Result.success(refreshed)
    }

    private fun fallbackCatalog(
        mode: TrackedMode,
        cached: List<CachedModeStopCatalogLocation>,
    ): ModeStopCatalog =
        if (cached.isNotEmpty()) {
            cached.toCachedModeStopCatalog(mode)
        } else {
            bundledModeStopCatalog(mode)
        }

    private fun bundledModeStopCatalog(mode: TrackedMode): ModeStopCatalog = ModeStopCatalog(
        mode = mode,
        locations = bundledAssetSource.getCatalogLocations(mode),
        updatedAtEpochMillis = 0L,
        source = ModeStopCatalogSource.OFFLINE_FALLBACK,
    )
}

private fun List<NetworkModeStopCatalogEntry>.toGroupedTransitLocations(): List<TransitLocation> =
    map { entry ->
        entry.location.toDomain() to entry.parentStation?.toDomain()
    }.groupByStation(
        locationOf = { (location, _) -> location },
        parentStationOf = { (_, parentStation) -> parentStation },
    ).map { it.location }
        .sortedWith(compareBy(TransitLocation::name, TransitLocation::id))

private fun List<CachedModeStopCatalogLocation>.isFreshAt(nowEpochMillis: Long): Boolean {
    val updatedAt = maxOfOrNull(CachedModeStopCatalogLocation::updatedAtEpochMillis) ?: 0L
    val ageMillis = nowEpochMillis - updatedAt
    return isNotEmpty() && updatedAt > 0L && ageMillis in 0 until MODE_STOP_CATALOG_FRESH_TTL_MILLIS
}

private fun List<CachedModeStopCatalogLocation>.toCachedModeStopCatalog(mode: TrackedMode): ModeStopCatalog =
    ModeStopCatalog(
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
        updatedAtEpochMillis = maxOfOrNull(CachedModeStopCatalogLocation::updatedAtEpochMillis) ?: 0L,
        source = ModeStopCatalogSource.CACHE,
    )

private fun TransitLocation.toCachedEntry(
    mode: TrackedMode,
    updatedAtEpochMillis: Long,
): CachedModeStopCatalogLocation = CachedModeStopCatalogLocation(
    trackedMode = mode.name,
    locationId = id,
    name = name,
    latitude = position.latitude,
    longitude = position.longitude,
    kind = kind.name,
    modes = modes.mapTo(linkedSetOf(), TransitMode::name),
    updatedAtEpochMillis = updatedAtEpochMillis,
)

private fun TrackedMode.toNetworkTrackedMode(): NetworkTrackedMode = when (this) {
    TrackedMode.METRO -> NetworkTrackedMode.METRO
    TrackedMode.FERRY -> NetworkTrackedMode.FERRY
    TrackedMode.COMMUTER_RAIL -> NetworkTrackedMode.COMMUTER_RAIL
    TrackedMode.TRAM -> NetworkTrackedMode.TRAM
}
