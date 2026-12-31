package com.proj.hslnav.core.data.catalog

import android.database.SQLException
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.diagnosticKind
import com.proj.hslnav.core.database.cache.ModeStopCatalogApiCache
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.groupByStation
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.catalog.ModeStopCatalogRemoteSource
import com.proj.hslnav.core.network.catalog.NetworkModeStopCatalogEntry
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val MODE_STOP_CATALOG_FRESH_TTL_MILLIS: Long = 30L * 24L * 60L * 60L * 1_000L

@Singleton
internal class DefaultModeStopCatalogRepository @Inject constructor(
    private val remoteSource: ModeStopCatalogRemoteSource,
    private val apiCache: ModeStopCatalogApiCache,
    private val bundledAssetSource: BundledModeStopCatalogAssetSource,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    @ApplicationScope applicationScope: CoroutineScope,
) : ModeStopCatalogRepository {
    private val refreshLock = Mutex()

    // Starting it again does nothing, so it runs once however many collectors there are.
    private val firstRefresh = applicationScope.launch(start = CoroutineStart.LAZY) { refreshIfStale() }

    override fun observeModeStopCatalogs(): Flow<List<ModeStopCatalog>> =
        apiCache.observeModeStopCatalogs()
            .map { cachedByMode ->
                TrackedMode.entries.map { mode -> cachedByMode[mode] ?: bundledModeStopCatalog(mode) }
            }
            .onStart { firstRefresh.start() }

    override suspend fun refreshIfStale(forceRefresh: Boolean) = withContext(dispatcher) {
        // A refresh that waited here finds the catalogs of the one before it fresh.
        refreshLock.withLock {
            TrackedMode.entries.forEach { mode ->
                val cached = readCache(mode)
                if (forceRefresh || cached == null || !cached.isFreshAt(clock.nowMillis())) {
                    refresh(mode, cached)
                }
            }
        }
    }

    private suspend fun refresh(mode: TrackedMode, cached: ModeStopCatalog?) {
        try {
            val locations = remoteSource.getModeStopCatalog(mode).entries.toGroupedTransitLocations()
            if (locations.isEmpty()) {
                logFallback(cached, cause = "empty_remote")
            } else {
                writeCache(
                    ModeStopCatalog(
                        mode = mode,
                        locations = locations,
                        updatedAtEpochMillis = clock.nowMillis(),
                        source = ModeStopCatalogSource.REMOTE,
                    ),
                )
            }
        } catch (error: NetworkFailure) {
            logFallback(cached, error.diagnosticKind())
        } catch (_: IllegalArgumentException) {
            logFallback(cached, cause = "invalid_response")
        }
    }

    private fun logFallback(cached: ModeStopCatalog?, cause: String) {
        val outcome = if (cached != null) "fallback_stale_cache" else "fallback_bundled"
        diagnostics.log(DiagnosticEvent.TransitDataProblem("mode_stop_catalog", outcome, cause))
    }

    // The API cache is disposable (ADR-0003): storage failures must not fail a catalog read.
    private suspend fun readCache(mode: TrackedMode): ModeStopCatalog? = try {
        apiCache.getModeStopCatalog(mode)
    } catch (error: SQLException) {
        logger.log(Level.WARNING, "Reading the ${mode.name} stop catalog cache failed", error)
        null
    }

    private suspend fun writeCache(catalog: ModeStopCatalog) {
        try {
            apiCache.replaceModeStopCatalog(catalog)
        } catch (error: SQLException) {
            logger.log(Level.WARNING, "Writing the ${catalog.mode.name} stop catalog cache failed", error)
        }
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
    groupByStation(
        locationOf = NetworkModeStopCatalogEntry::location,
        parentStationOf = NetworkModeStopCatalogEntry::parentStation,
    ).map { it.location }
        .sortedWith(compareBy(TransitLocation::name, TransitLocation::id))

private fun ModeStopCatalog.isFreshAt(nowEpochMillis: Long): Boolean {
    val ageMillis = nowEpochMillis - updatedAtEpochMillis
    return updatedAtEpochMillis > 0L && ageMillis in 0 until MODE_STOP_CATALOG_FRESH_TTL_MILLIS
}
