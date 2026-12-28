package com.proj.hslnav.core.data.catalog

import android.database.SQLException
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.FakeClock
import com.proj.hslnav.core.database.cache.CachedModeStopCatalogLocation
import com.proj.hslnav.core.database.cache.ModeStopCatalogApiCache
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.catalog.ModeStopCatalogRemoteSource
import com.proj.hslnav.core.network.catalog.NetworkModeStopCatalog
import com.proj.hslnav.core.network.catalog.NetworkModeStopCatalogEntry
import com.proj.hslnav.core.network.catalog.NetworkTrackedMode
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultModeStopCatalogRepositoryTest {
    private val bundledAssetSource = BundledModeStopCatalogAssetSource(Dispatchers.Unconfined)

    @Test
    fun emitsBundledOfflineFallbackForAllFourTrackedModesWhenCacheIsEmpty() = runTest {
        val cache = InMemoryModeStopCatalogApiCache()
        val remote = FailingModeStopCatalogRemoteSource(NetworkFailure.Configuration())
        val repository = createRepository(remote, cache, bundledAssetSource, DeviceClock())

        val catalogs = repository.observeModeStopCatalogs().first()

        assertEquals(TrackedMode.entries, catalogs.map { it.mode })
        assertTrue(catalogs.all { it.source == ModeStopCatalogSource.OFFLINE_FALLBACK })
        assertEquals(30, catalogs.first { it.mode == TrackedMode.METRO }.locations.size)
        assertTrue(catalogs.first { it.mode == TrackedMode.FERRY }.locations.size >= 5)
        assertTrue(catalogs.first { it.mode == TrackedMode.COMMUTER_RAIL }.locations.size >= 20)
        assertTrue(catalogs.first { it.mode == TrackedMode.TRAM }.locations.size >= 20)
    }

    @Test
    fun groupsRemoteChildStopsByParentStationAndDeduplicatesAcrossRoutes() = runTest {
        val cache = InMemoryModeStopCatalogApiCache()
        val kamppiParent = NetworkTransitLocation(
            id = "HSL:1000002",
            name = "Kamppi",
            latitude = 60.1689,
            longitude = 24.9317,
            kind = NetworkTransitLocationKind.STATION,
            modes = setOf(NetworkTransitMode.METRO),
        )
        val remote = object : ModeStopCatalogRemoteSource {
            override suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog =
                NetworkModeStopCatalog(
                    mode = mode,
                    entries = listOf(
                        NetworkModeStopCatalogEntry(
                            location = NetworkTransitLocation(
                                id = "HSL:1020601",
                                name = "Kamppi platform 1",
                                latitude = 60.1689,
                                longitude = 24.9317,
                                kind = NetworkTransitLocationKind.STOP,
                                modes = setOf(NetworkTransitMode.METRO),
                            ),
                            parentStation = kamppiParent,
                        ),
                        NetworkModeStopCatalogEntry(
                            location = NetworkTransitLocation(
                                id = "HSL:1020602",
                                name = "Kamppi platform 2",
                                latitude = 60.1689,
                                longitude = 24.9317,
                                kind = NetworkTransitLocationKind.STOP,
                                modes = setOf(NetworkTransitMode.METRO),
                            ),
                            parentStation = kamppiParent,
                        ),
                        NetworkModeStopCatalogEntry(
                            location = NetworkTransitLocation(
                                id = "HSL:1000001",
                                name = "Rautatientori",
                                latitude = 60.1712,
                                longitude = 24.9414,
                                kind = NetworkTransitLocationKind.STATION,
                                modes = setOf(NetworkTransitMode.METRO),
                            ),
                            parentStation = null,
                        ),
                    ),
                )
        }
        val repository = createRepository(
            remoteSource = remote,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 10_000L },
        )

        val catalog = repository.getModeStopCatalog(TrackedMode.METRO).getOrThrow()

        assertEquals(listOf("HSL:1000002", "HSL:1000001"), catalog.locations.map { it.id })
        assertEquals(listOf("Kamppi", "Rautatientori"), catalog.locations.map { it.name })
        assertEquals(setOf(TransitLocationKind.STATION), catalog.locations.map { it.kind }.toSet())
        assertEquals(setOf(TransitMode.METRO), catalog.locations.first().modes)
    }

    @Test
    fun remoteRefreshCachesInRoomAndSubsequentFreshReadsUseCache() = runTest {
        var now = 10_000L
        val cache = InMemoryModeStopCatalogApiCache()
        var remoteCalls = 0
        val remote = object : ModeStopCatalogRemoteSource {
            override suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog {
                remoteCalls++
                return sampleRemoteCatalog(mode, locationId = "HSL:remote-$remoteCalls")
            }
        }
        val repository = createRepository(
            remoteSource = remote,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        val firstFetch = repository.getModeStopCatalog(TrackedMode.METRO).getOrThrow()
        assertEquals(ModeStopCatalogSource.REMOTE, firstFetch.source)
        assertEquals(10_000L, firstFetch.updatedAtEpochMillis)

        now += MODE_STOP_CATALOG_FRESH_TTL_MILLIS - 1L
        val cachedFetch = repository.getModeStopCatalog(TrackedMode.METRO).getOrThrow()
        assertEquals(ModeStopCatalogSource.CACHE, cachedFetch.source)
        assertEquals(1, remoteCalls)

        val observedMetro = repository.observeModeStopCatalogs().first()
            .first { it.mode == TrackedMode.METRO }
        assertEquals(ModeStopCatalogSource.CACHE, observedMetro.source)
        assertEquals(listOf("HSL:remote-1"), observedMetro.locations.map { it.id })
    }

    @Test
    fun staleCacheBeyondThirtyDaysTriggersRemoteRefresh() = runTest {
        var now = 10_000L
        val cache = InMemoryModeStopCatalogApiCache()
        var remoteCalls = 0
        val remote = object : ModeStopCatalogRemoteSource {
            override suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog {
                remoteCalls++
                return sampleRemoteCatalog(mode, locationId = "HSL:v$remoteCalls")
            }
        }
        val repository = createRepository(
            remoteSource = remote,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        repository.getModeStopCatalog(TrackedMode.METRO).getOrThrow()
        now += MODE_STOP_CATALOG_FRESH_TTL_MILLIS

        val refreshed = repository.getModeStopCatalog(TrackedMode.METRO).getOrThrow()
        assertEquals(ModeStopCatalogSource.REMOTE, refreshed.source)
        assertEquals(listOf("HSL:v2"), refreshed.locations.map { it.id })
        assertEquals(2, remoteCalls)
    }

    @Test
    fun staleCacheOfAnyAgeIsServedWhenRemoteFails() = runTest {
        val now = 10_000L + MODE_STOP_CATALOG_FRESH_TTL_MILLIS * 5
        val cache = InMemoryModeStopCatalogApiCache()
        cache.replaceModeStopCatalog(
            trackedMode = TrackedMode.FERRY.name,
            locations = listOf(
                CachedModeStopCatalogLocation(
                    trackedMode = TrackedMode.FERRY.name,
                    locationId = "HSL:1000201",
                    name = "Suomenlinna (päälaituri)",
                    latitude = 60.1489,
                    longitude = 24.9841,
                    kind = "STOP",
                    modes = setOf("FERRY"),
                    updatedAtEpochMillis = 4_000L,
                ),
            ),
        )
        val repository = createRepository(
            remoteSource = FailingModeStopCatalogRemoteSource(NetworkFailure.Transport(IllegalStateException())),
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        val result = repository.getModeStopCatalog(TrackedMode.FERRY).getOrThrow()
        assertEquals(ModeStopCatalogSource.CACHE, result.source)
        assertEquals(listOf("HSL:1000201"), result.locations.map { it.id })
    }

    @Test
    fun missingApiKeyAlwaysServesBundledFallback() = runTest {
        val now = 10_000L + MODE_STOP_CATALOG_FRESH_TTL_MILLIS * 2
        val cache = InMemoryModeStopCatalogApiCache()
        cache.replaceModeStopCatalog(
            trackedMode = TrackedMode.FERRY.name,
            locations = listOf(
                CachedModeStopCatalogLocation(
                    trackedMode = TrackedMode.FERRY.name,
                    locationId = "HSL:stale-ferry",
                    name = "Stale Ferry",
                    latitude = 60.1489,
                    longitude = 24.9841,
                    kind = "STOP",
                    modes = setOf("FERRY"),
                    updatedAtEpochMillis = 4_000L,
                ),
            ),
        )
        val repository = createRepository(
            remoteSource = FailingModeStopCatalogRemoteSource(NetworkFailure.Configuration()),
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        val result = repository.getModeStopCatalog(TrackedMode.FERRY).getOrThrow()
        assertEquals(ModeStopCatalogSource.OFFLINE_FALLBACK, result.source)
        assertTrue(result.locations.size >= 5)
    }

    @Test
    fun bundledStopsInsteadOfCurrentOnesAreLogged() = runTest {
        val diagnostics = FakeDiagnostics()
        val repository = createRepository(
            remoteSource = FailingModeStopCatalogRemoteSource(NetworkFailure.Transport(UnknownHostException())),
            apiCache = InMemoryModeStopCatalogApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 5_000L },
            diagnostics = diagnostics,
        )

        repository.getModeStopCatalog(TrackedMode.FERRY).getOrThrow()

        assertEquals(
            listOf(DiagnosticEvent.TransitDataProblem("mode_stop_catalog", "fallback_bundled", "transport_no_dns")),
            diagnostics.events,
        )
    }

    @Test
    fun failedForceRefreshFallsBackToExistingCacheWithoutClearingIt() = runTest {
        val cache = InMemoryModeStopCatalogApiCache()
        cache.replaceModeStopCatalog(
            trackedMode = TrackedMode.FERRY.name,
            locations = listOf(
                CachedModeStopCatalogLocation(
                    trackedMode = TrackedMode.FERRY.name,
                    locationId = "HSL:1000201",
                    name = "Suomenlinna (päälaituri)",
                    latitude = 60.1489,
                    longitude = 24.9841,
                    kind = "STOP",
                    modes = setOf("FERRY"),
                    updatedAtEpochMillis = 4_000L,
                ),
            ),
        )
        val repository = createRepository(
            remoteSource = FailingModeStopCatalogRemoteSource(NetworkFailure.Transport(IllegalStateException())),
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 5_000L },
        )

        val result = repository.getModeStopCatalog(TrackedMode.FERRY, forceRefresh = true).getOrThrow()
        assertEquals(ModeStopCatalogSource.CACHE, result.source)
        assertEquals(listOf("HSL:1000201"), result.locations.map { it.id })
    }

    @Test
    fun refreshAllModeStopCatalogsSkipsFreshModesByDefaultAndRefreshesWhenForced() = runTest {
        val now = 100_000L
        val cache = InMemoryModeStopCatalogApiCache()
        cache.replaceModeStopCatalog(
            trackedMode = TrackedMode.METRO.name,
            locations = listOf(
                CachedModeStopCatalogLocation(
                    trackedMode = TrackedMode.METRO.name,
                    locationId = "HSL:fresh-metro",
                    name = "Kamppi",
                    latitude = 60.1689,
                    longitude = 24.9317,
                    kind = "STATION",
                    modes = setOf("METRO"),
                    updatedAtEpochMillis = now - 1_000L,
                ),
            ),
        )
        val fetchedModes = mutableListOf<NetworkTrackedMode>()
        val remote = object : ModeStopCatalogRemoteSource {
            override suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog {
                fetchedModes += mode
                return sampleRemoteCatalog(mode, locationId = "HSL:${mode.name}")
            }
        }
        val repository = createRepository(
            remoteSource = remote,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        val defaultRefresh = repository.refreshAllModeStopCatalogs().getOrThrow()
        assertEquals(TrackedMode.entries.size, defaultRefresh.size)
        assertEquals(
            setOf(NetworkTrackedMode.FERRY, NetworkTrackedMode.COMMUTER_RAIL, NetworkTrackedMode.TRAM),
            fetchedModes.toSet(),
        )

        fetchedModes.clear()
        repository.refreshAllModeStopCatalogs(forceRefresh = true).getOrThrow()
        assertEquals(NetworkTrackedMode.entries.toSet(), fetchedModes.toSet())
    }

    @Test
    fun cacheStorageFailuresStillServeRemoteOrBundledCatalogs() = runTest {
        val brokenCache = object : ModeStopCatalogApiCache {
            override fun observeModeStopCatalogLocations() =
                MutableStateFlow<Map<String, List<CachedModeStopCatalogLocation>>>(emptyMap())

            override suspend fun getModeStopCatalogLocations(
                trackedMode: String,
            ): List<CachedModeStopCatalogLocation> = throw SQLException("disk read failed")

            override suspend fun replaceModeStopCatalog(
                trackedMode: String,
                locations: List<CachedModeStopCatalogLocation>,
            ): Unit = throw SQLException("disk full")
        }
        val workingRemote = object : ModeStopCatalogRemoteSource {
            override suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog =
                sampleRemoteCatalog(mode, locationId = "HSL:${mode.name}")
        }
        val offlineRemote = FailingModeStopCatalogRemoteSource(NetworkFailure.Transport(IllegalStateException()))

        val online = createRepository(workingRemote, brokenCache, bundledAssetSource, DeviceClock())
            .refreshAllModeStopCatalogs().getOrThrow()
        val offline = createRepository(offlineRemote, brokenCache, bundledAssetSource, DeviceClock())
            .refreshAllModeStopCatalogs().getOrThrow()

        assertEquals(TrackedMode.entries.size, online.size)
        assertTrue(online.all { it.source == ModeStopCatalogSource.REMOTE })
        assertTrue(offline.all { it.source == ModeStopCatalogSource.OFFLINE_FALLBACK })
    }

    private fun sampleRemoteCatalog(
        mode: NetworkTrackedMode,
        locationId: String,
    ): NetworkModeStopCatalog = NetworkModeStopCatalog(
        mode = mode,
        entries = listOf(
            NetworkModeStopCatalogEntry(
                location = NetworkTransitLocation(
                    id = locationId,
                    name = "Rautatientori",
                    latitude = 60.1712,
                    longitude = 24.9414,
                    kind = NetworkTransitLocationKind.STATION,
                    modes = setOf(NetworkTransitMode.METRO),
                ),
            ),
        ),
    )
}

private fun createRepository(
    remoteSource: ModeStopCatalogRemoteSource,
    apiCache: ModeStopCatalogApiCache,
    bundledAssetSource: BundledModeStopCatalogAssetSource,
    clock: DeviceClock,
    diagnostics: Diagnostics = FakeDiagnostics(),
) = DefaultModeStopCatalogRepository(
    remoteSource,
    apiCache,
    bundledAssetSource,
    clock,
    diagnostics,
)

private class FailingModeStopCatalogRemoteSource(
    private val failure: Throwable,
) : ModeStopCatalogRemoteSource {
    override suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog = throw failure
}

internal class InMemoryModeStopCatalogApiCache : ModeStopCatalogApiCache {
    private val state = MutableStateFlow<Map<String, List<CachedModeStopCatalogLocation>>>(emptyMap())

    override fun observeModeStopCatalogLocations(): Flow<Map<String, List<CachedModeStopCatalogLocation>>> = state

    override suspend fun getModeStopCatalogLocations(trackedMode: String): List<CachedModeStopCatalogLocation> =
        state.value[trackedMode].orEmpty()

    override suspend fun replaceModeStopCatalog(
        trackedMode: String,
        locations: List<CachedModeStopCatalogLocation>,
    ) {
        state.value = state.value + (trackedMode to locations)
    }
}
