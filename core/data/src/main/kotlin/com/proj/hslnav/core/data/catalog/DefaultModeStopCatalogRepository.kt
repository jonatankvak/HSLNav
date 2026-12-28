package com.proj.hslnav.core.data.catalog

import android.database.SQLException
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.data.recording.diagnosticSummary
import com.proj.hslnav.core.data.recording.sanitizeDiagnosticDetail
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
import java.util.logging.Level
import java.util.logging.Logger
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
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val fieldRecorder: FieldRecorder = NoOpFieldRecorder,
) : ModeStopCatalogRepository {
    @Inject
    constructor(
        remoteSource: ModeStopCatalogRemoteSource,
        apiCache: ModeStopCatalogApiCache,
        bundledAssetSource: BundledModeStopCatalogAssetSource,
        fieldRecorder: FieldRecorder,
    ) : this(
        remoteSource = remoteSource,
        apiCache = apiCache,
        bundledAssetSource = bundledAssetSource,
        clockMillis = System::currentTimeMillis,
        fieldRecorder = fieldRecorder,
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
        val cached = readCache(mode)
        val now = clockMillis()
        if (!forceRefresh && cached.isFreshAt(now)) {
            return Result.success(cached.toCachedModeStopCatalog(mode))
        }

        return try {
            val remote = remoteSource.getModeStopCatalog(mode.toNetworkTrackedMode())
            val writeTime = clockMillis()
            val domainLocations = remote.entries.toGroupedTransitLocations()
            if (domainLocations.isNotEmpty()) {
                writeCache(mode, domainLocations.map { it.toCachedEntry(mode, writeTime) })
                recordCatalogResult(mode, "remote_ok", domainLocations.size, cause = null)
                Result.success(
                    ModeStopCatalog(
                        mode = mode,
                        locations = domainLocations,
                        updatedAtEpochMillis = writeTime,
                        source = ModeStopCatalogSource.REMOTE,
                    ),
                )
            } else {
                val fallback = fallbackCatalog(mode, cached)
                recordCatalogResult(mode, fallback.fallbackOutcome(), fallback.locations.size, cause = "empty_remote")
                Result.success(fallback)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: NetworkFailure.Configuration) {
            val bundled = bundledModeStopCatalog(mode)
            recordCatalogResult(mode, "fallback_bundled", bundled.locations.size, cause = error.diagnosticSummary())
            Result.success(bundled)
        } catch (error: NetworkFailure) {
            val fallback = fallbackCatalog(mode, cached)
            recordCatalogResult(
                mode = mode,
                outcome = fallback.fallbackOutcome(),
                itemCount = fallback.locations.size,
                cause = error.diagnosticSummary(),
            )
            Result.success(fallback)
        } catch (error: IllegalArgumentException) {
            val fallback = fallbackCatalog(mode, cached)
            recordCatalogResult(
                mode = mode,
                outcome = fallback.fallbackOutcome(),
                itemCount = fallback.locations.size,
                cause = "invalid_response:${sanitizeDiagnosticDetail(error.message).orEmpty()}",
            )
            Result.success(fallback)
        }
    }

    private fun recordCatalogResult(mode: TrackedMode, outcome: String, itemCount: Int, cause: String?) {
        fieldRecorder.record(
            FieldRecordingEvent.RequestResult(
                ts = clockMillis(),
                api = "mode_stop_catalog",
                outcome = outcome,
                target = mode.name,
                itemCount = itemCount,
                cause = cause,
            ),
            flushImmediately = cause != null,
        )
    }

    private fun ModeStopCatalog.fallbackOutcome(): String =
        if (source == ModeStopCatalogSource.CACHE) "fallback_stale_cache" else "fallback_bundled"

    override suspend fun refreshAllModeStopCatalogs(forceRefresh: Boolean): Result<List<ModeStopCatalog>> {
        val refreshed = mutableListOf<ModeStopCatalog>()
        for (mode in TrackedMode.entries) {
            val catalog = getModeStopCatalog(mode = mode, forceRefresh = forceRefresh)
                .getOrElse { return Result.failure(it) }
            refreshed += catalog
        }
        return Result.success(refreshed)
    }

    // The API cache is disposable (ADR-0003): storage failures must not fail a catalog read.
    private suspend fun readCache(mode: TrackedMode): List<CachedModeStopCatalogLocation> = try {
        apiCache.getModeStopCatalogLocations(mode.name)
    } catch (error: SQLException) {
        logger.log(Level.WARNING, "Reading the ${mode.name} stop catalog cache failed", error)
        emptyList()
    }

    private suspend fun writeCache(
        mode: TrackedMode,
        locations: List<CachedModeStopCatalogLocation>,
    ) {
        try {
            apiCache.replaceModeStopCatalog(trackedMode = mode.name, locations = locations)
        } catch (error: SQLException) {
            logger.log(Level.WARNING, "Writing the ${mode.name} stop catalog cache failed", error)
        }
    }

    private suspend fun fallbackCatalog(
        mode: TrackedMode,
        cached: List<CachedModeStopCatalogLocation>,
    ): ModeStopCatalog =
        if (cached.isNotEmpty()) {
            cached.toCachedModeStopCatalog(mode)
        } else {
            bundledModeStopCatalog(mode)
        }

    private suspend fun bundledModeStopCatalog(mode: TrackedMode): ModeStopCatalog = ModeStopCatalog(
        mode = mode,
        locations = bundledAssetSource.getCatalogLocations(mode),
        updatedAtEpochMillis = 0L,
        source = ModeStopCatalogSource.OFFLINE_FALLBACK,
    )

    private companion object {
        val logger: Logger = Logger.getLogger("ModeStopCatalogRepository")
    }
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
