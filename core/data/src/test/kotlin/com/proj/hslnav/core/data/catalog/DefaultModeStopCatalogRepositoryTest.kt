package com.proj.hslnav.core.data.catalog

import android.database.SQLException
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.database.cache.ModeStopCatalogApiCache
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.catalog.ModeStopCatalogRemoteSource
import com.proj.hslnav.core.network.catalog.NetworkModeStopCatalog
import com.proj.hslnav.core.network.catalog.NetworkModeStopCatalogEntry
import com.proj.hslnav.core.testing.fakes.FakeClock
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import java.net.UnknownHostException
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultModeStopCatalogRepositoryTest {
    private val cache = InMemoryModeStopCatalogApiCache()
    private val remote = FakeModeStopCatalogRemoteSource()
    private val diagnostics = FakeDiagnostics()
    private var now = 10_000L

    @Test
    fun missingApiKeyServesBundledFallbackForAllFourTrackedModes() = runTest {
        remote.respond = { throw NetworkFailure.Configuration() }
        val repository = createRepository()

        repository.observeModeStopCatalogs().first()
        runCurrent()
        val catalogs = repository.observeModeStopCatalogs().first()

        assertEquals(TrackedMode.entries, catalogs.map { it.mode })
        assertTrue(catalogs.all { it.source == ModeStopCatalogSource.OFFLINE_FALLBACK })
        assertEquals(30, catalogs.first { it.mode == TrackedMode.METRO }.locations.size)
        assertTrue(catalogs.first { it.mode == TrackedMode.FERRY }.locations.size >= 5)
        assertTrue(catalogs.first { it.mode == TrackedMode.COMMUTER_RAIL }.locations.size >= 20)
        assertTrue(catalogs.first { it.mode == TrackedMode.TRAM }.locations.size >= 20)
    }

    @Test
    fun missingApiKeyStillServesCatalogsCachedByAnEarlierBuild() = runTest {
        cache.replaceModeStopCatalog(savedCatalog(TrackedMode.FERRY, "HSL:1000201", updatedAt = 4_000L))
        now += MODE_STOP_CATALOG_FRESH_TTL_MILLIS * 2
        remote.respond = { throw NetworkFailure.Configuration() }
        val repository = createRepository()

        repository.refreshIfStale()

        val ferry = repository.observedCatalog(TrackedMode.FERRY)
        assertEquals(ModeStopCatalogSource.CACHE, ferry.source)
        assertEquals(setOf("HSL:1000201"), ferry.locationIds())
        assertEquals(
            TrackedMode.entries.map { if (it == TrackedMode.FERRY) "fallback_stale_cache" else "fallback_bundled" },
            diagnostics.events.map { (it as DiagnosticEvent.TransitDataProblem).outcome },
        )
    }

    @Test
    fun failedAutomaticRefreshIsNotRepeated() = runTest {
        remote.respond = { throw NetworkFailure.Transport(UnknownHostException()) }
        val repository = createRepository()

        repeat(2) {
            repository.observeModeStopCatalogs().first()
            runCurrent()
        }

        assertEquals(TrackedMode.entries, remote.requestedModes)
    }

    @Test
    fun nothingIsRefreshedUntilCatalogsAreObserved() = runTest {
        val repository = createRepository()
        val catalogs = repository.observeModeStopCatalogs()
        runCurrent()
        assertTrue(remote.requestedModes.isEmpty())

        catalogs.first()
        runCurrent()
        assertEquals(TrackedMode.entries, remote.requestedModes)
    }

    @Test
    fun observingServesStaleCatalogsAtOnceWhileOneRefreshReplacesThem() = runTest {
        TrackedMode.entries.forEach { cache.replaceModeStopCatalog(savedCatalog(it, "HSL:old", updatedAt = 1L)) }
        now = 1L + MODE_STOP_CATALOG_FRESH_TTL_MILLIS
        val network = CompletableDeferred<Unit>()
        remote.respond = { mode ->
            network.await()
            remoteCatalog(mode, "HSL:new")
        }
        val repository = createRepository()
        val seenByProfile = mutableListOf<List<ModeStopCatalog>>()

        backgroundScope.launch { repository.observeModeStopCatalogs().collect(seenByProfile::add) }
        backgroundScope.launch { repository.observeModeStopCatalogs().collect {} }
        runCurrent()

        assertEquals(setOf("HSL:old"), seenByProfile.single().locationIds())
        assertEquals(listOf(TrackedMode.entries.first()), remote.requestedModes)

        network.complete(Unit)
        runCurrent()
        repository.observeModeStopCatalogs().first()
        runCurrent()

        assertEquals(setOf("HSL:new"), seenByProfile.last().locationIds())
        assertEquals(TrackedMode.entries, remote.requestedModes)
    }

    @Test
    fun refreshGoesOnWhenTheCollectorThatStartedItIsGone() = runTest {
        val network = CompletableDeferred<Unit>()
        remote.respond = { mode ->
            network.await()
            remoteCatalog(mode, "HSL:new")
        }
        val repository = createRepository()
        val collector = backgroundScope.launch { repository.observeModeStopCatalogs().collect {} }
        runCurrent()

        collector.cancel()
        network.complete(Unit)
        runCurrent()

        assertEquals(setOf("HSL:new"), repository.observeModeStopCatalogs().first().locationIds())
    }

    @Test
    fun overlappingRefreshesLoadEachCatalogOnce() = runTest {
        val network = CompletableDeferred<Unit>()
        remote.respond = { mode ->
            network.await()
            remoteCatalog(mode, "HSL:new")
        }
        val repository = createRepository()

        repository.observeModeStopCatalogs().first()
        repeat(2) { launch { repository.refreshIfStale() } }
        runCurrent()
        network.complete(Unit)
        runCurrent()

        assertEquals(TrackedMode.entries, remote.requestedModes)
    }

    @Test
    fun catalogsAreFreshForThirtyDays() = runTest {
        val repository = createRepository()
        repository.refreshIfStale()
        assertEquals(TrackedMode.entries, remote.requestedModes)
        assertEquals(10_000L, cache.getModeStopCatalog(TrackedMode.METRO)?.updatedAtEpochMillis)
        remote.requestedModes.clear()

        now += MODE_STOP_CATALOG_FRESH_TTL_MILLIS - 1L
        repository.refreshIfStale()
        assertTrue(remote.requestedModes.isEmpty())

        now += 1L
        repository.refreshIfStale()
        assertEquals(TrackedMode.entries, remote.requestedModes)
        assertEquals(now, cache.getModeStopCatalog(TrackedMode.METRO)?.updatedAtEpochMillis)
    }

    @Test
    fun onlyStaleModesAreRefreshedUnlessForced() = runTest {
        cache.replaceModeStopCatalog(savedCatalog(TrackedMode.METRO, "HSL:fresh-metro", updatedAt = now - 1_000L))
        val repository = createRepository()

        repository.refreshIfStale()
        assertEquals(TrackedMode.entries - TrackedMode.METRO, remote.requestedModes)
        assertEquals(setOf("HSL:fresh-metro"), repository.observedCatalog(TrackedMode.METRO).locationIds())

        remote.requestedModes.clear()
        repository.refreshIfStale(forceRefresh = true)
        assertEquals(TrackedMode.entries, remote.requestedModes)
        assertEquals(setOf("HSL:remote"), repository.observedCatalog(TrackedMode.METRO).locationIds())
    }

    @Test
    fun staleCacheOfAnyAgeIsServedWhenRemoteFails() = runTest {
        cache.replaceModeStopCatalog(savedCatalog(TrackedMode.FERRY, "HSL:1000201", updatedAt = 4_000L))
        now += MODE_STOP_CATALOG_FRESH_TTL_MILLIS * 5
        remote.respond = { throw NetworkFailure.Transport(UnknownHostException()) }
        val repository = createRepository()

        repository.refreshIfStale()

        val ferry = repository.observedCatalog(TrackedMode.FERRY)
        assertEquals(ModeStopCatalogSource.CACHE, ferry.source)
        assertEquals(setOf("HSL:1000201"), ferry.locationIds())
        assertEquals(
            ModeStopCatalogSource.OFFLINE_FALLBACK,
            repository.observedCatalog(TrackedMode.METRO).source,
        )
        assertEquals(
            TrackedMode.entries.map { mode ->
                problem(
                    outcome = if (mode == TrackedMode.FERRY) "fallback_stale_cache" else "fallback_bundled",
                    cause = "transport_no_dns",
                )
            },
            diagnostics.events,
        )
    }

    @Test
    fun failedForceRefreshKeepsTheFreshCache() = runTest {
        cache.replaceModeStopCatalog(savedCatalog(TrackedMode.FERRY, "HSL:1000201", updatedAt = 4_000L))
        remote.respond = { throw NetworkFailure.Transport(IllegalStateException()) }
        val repository = createRepository()

        repository.refreshIfStale(forceRefresh = true)

        assertEquals(TrackedMode.entries, remote.requestedModes)
        assertEquals(setOf("HSL:1000201"), repository.observedCatalog(TrackedMode.FERRY).locationIds())
    }

    @Test
    fun unusableResponsesKeepTheCache() = runTest {
        TrackedMode.entries.forEach { cache.replaceModeStopCatalog(savedCatalog(it, "HSL:old", updatedAt = 4_000L)) }
        remote.respond = { mode ->
            require(mode != TrackedMode.TRAM) { "invalid tram stop" }
            NetworkModeStopCatalog(mode, entries = emptyList())
        }
        val repository = createRepository()

        repository.refreshIfStale(forceRefresh = true)

        assertEquals(setOf("HSL:old"), repository.observeModeStopCatalogs().first().locationIds())
        assertEquals(
            TrackedMode.entries.map { mode ->
                problem("fallback_stale_cache", if (mode == TrackedMode.TRAM) "invalid_response" else "empty_remote")
            },
            diagnostics.events,
        )
    }

    @Test
    fun cacheStorageFailuresStillServeBundledCatalogs() = runTest {
        val brokenCache = object : ModeStopCatalogApiCache {
            override fun observeModeStopCatalogs() = flowOf(emptyMap<TrackedMode, ModeStopCatalog>())

            override suspend fun getModeStopCatalog(mode: TrackedMode): ModeStopCatalog? =
                throw SQLException("disk read failed")

            override suspend fun replaceModeStopCatalog(catalog: ModeStopCatalog): Unit =
                throw SQLException("disk full")
        }
        val repository = createRepository(apiCache = brokenCache)

        repository.refreshIfStale()

        assertEquals(TrackedMode.entries, remote.requestedModes)
        assertTrue(
            repository.observeModeStopCatalogs().first()
                .all { it.source == ModeStopCatalogSource.OFFLINE_FALLBACK },
        )
    }

    @Test
    fun refreshesOnTheGivenDispatcher() = runTest {
        val background = StandardTestDispatcher(testScheduler, name = "background")
        val usedDispatchers = mutableSetOf<ContinuationInterceptor?>()
        remote.respond = { mode ->
            usedDispatchers += currentCoroutineContext()[ContinuationInterceptor]
            remoteCatalog(mode, "HSL:remote")
        }

        createRepository(dispatcher = background).refreshIfStale()

        assertEquals(setOf<ContinuationInterceptor?>(background), usedDispatchers)
    }

    @Test
    fun groupsRemoteChildStopsByParentStationAndDeduplicatesAcrossRoutes() = runTest {
        val kamppiParent = TransitLocation(
            id = "HSL:1000002",
            name = "Kamppi",
            position = GeoPoint(60.1689, 24.9317),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO),
        )
        remote.respond = { mode ->
            NetworkModeStopCatalog(
                mode = mode,
                entries = listOf(
                    NetworkModeStopCatalogEntry(
                        location = TransitLocation(
                            id = "HSL:1020601",
                            name = "Kamppi platform 1",
                            position = GeoPoint(60.1689, 24.9317),
                            kind = TransitLocationKind.STOP,
                            modes = setOf(TransitMode.METRO),
                        ),
                        parentStation = kamppiParent,
                    ),
                    NetworkModeStopCatalogEntry(
                        location = TransitLocation(
                            id = "HSL:1020602",
                            name = "Kamppi platform 2",
                            position = GeoPoint(60.1689, 24.9317),
                            kind = TransitLocationKind.STOP,
                            modes = setOf(TransitMode.METRO),
                        ),
                        parentStation = kamppiParent,
                    ),
                    NetworkModeStopCatalogEntry(
                        location = TransitLocation(
                            id = "HSL:1000001",
                            name = "Rautatientori",
                            position = GeoPoint(60.1712, 24.9414),
                            kind = TransitLocationKind.STATION,
                            modes = setOf(TransitMode.METRO),
                        ),
                        parentStation = null,
                    ),
                ),
            )
        }
        val repository = createRepository()

        repository.refreshIfStale()

        val catalog = repository.observedCatalog(TrackedMode.METRO)
        assertEquals(listOf("HSL:1000002", "HSL:1000001"), catalog.locations.map { it.id })
        assertEquals(listOf("Kamppi", "Rautatientori"), catalog.locations.map { it.name })
        assertEquals(setOf(TransitLocationKind.STATION), catalog.locations.map { it.kind }.toSet())
        assertEquals(setOf(TransitMode.METRO), catalog.locations.first().modes)
    }

    private fun TestScope.createRepository(
        apiCache: ModeStopCatalogApiCache = cache,
        dispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
    ): ModeStopCatalogRepository = DefaultModeStopCatalogRepository(
        remoteSource = remote,
        apiCache = apiCache,
        bundledAssetSource = BundledModeStopCatalogAssetSource(Dispatchers.Unconfined),
        clock = FakeClock { now },
        diagnostics = diagnostics,
        dispatcher = dispatcher,
        applicationScope = backgroundScope,
    )

    private suspend fun ModeStopCatalogRepository.observedCatalog(mode: TrackedMode): ModeStopCatalog =
        observeModeStopCatalogs().first().first { it.mode == mode }

    private fun ModeStopCatalog.locationIds(): Set<String> = locations.map { it.id }.toSet()

    private fun List<ModeStopCatalog>.locationIds(): Set<String> = flatMap { it.locationIds() }.toSet()

    private fun problem(outcome: String, cause: String) =
        DiagnosticEvent.TransitDataProblem("mode_stop_catalog", outcome, cause)

    private fun savedCatalog(mode: TrackedMode, id: String, updatedAt: Long) = ModeStopCatalog(
        mode = mode,
        locations = listOf(location(mode, id)),
        updatedAtEpochMillis = updatedAt,
        source = ModeStopCatalogSource.REMOTE,
    )
}

private class FakeModeStopCatalogRemoteSource : ModeStopCatalogRemoteSource {
    val requestedModes = mutableListOf<TrackedMode>()
    var respond: suspend (TrackedMode) -> NetworkModeStopCatalog = { remoteCatalog(it, "HSL:remote") }

    override suspend fun getModeStopCatalog(mode: TrackedMode): NetworkModeStopCatalog {
        requestedModes += mode
        return respond(mode)
    }
}

private fun remoteCatalog(mode: TrackedMode, locationId: String) = NetworkModeStopCatalog(
    mode = mode,
    entries = listOf(NetworkModeStopCatalogEntry(location = location(mode, locationId))),
)

private fun location(mode: TrackedMode, id: String) = TransitLocation(
    id = id,
    name = "Rautatientori",
    position = GeoPoint(60.1712, 24.9414),
    kind = TransitLocationKind.STATION,
    modes = setOf(mode.transitMode),
)

internal class InMemoryModeStopCatalogApiCache : ModeStopCatalogApiCache {
    private val state = MutableStateFlow<Map<TrackedMode, ModeStopCatalog>>(emptyMap())

    override fun observeModeStopCatalogs(): Flow<Map<TrackedMode, ModeStopCatalog>> = state

    override suspend fun getModeStopCatalog(mode: TrackedMode): ModeStopCatalog? = state.value[mode]

    override suspend fun replaceModeStopCatalog(catalog: ModeStopCatalog) {
        state.value += catalog.mode to catalog.copy(source = ModeStopCatalogSource.CACHE)
    }
}
