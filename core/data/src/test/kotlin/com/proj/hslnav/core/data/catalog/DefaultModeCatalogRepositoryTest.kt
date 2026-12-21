package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.database.cache.CachedModeCatalogLocation
import com.proj.hslnav.core.database.cache.ModeCatalogApiCache
import com.proj.hslnav.core.model.CatalogMode
import com.proj.hslnav.core.model.ModeCatalogSource
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.catalog.ModeCatalogRemoteSource
import com.proj.hslnav.core.network.catalog.NetworkCatalogMode
import com.proj.hslnav.core.network.catalog.NetworkModeCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultModeCatalogRepositoryTest {
    private val bundledAssetSource = BundledModeCatalogAssetSource()

    @Test
    fun emitsBundledOfflineFallbackForAllFourCatalogModesWhenCacheIsEmpty() = runTest {
        val cache = InMemoryModeCatalogApiCache()
        val remote = FailingModeCatalogRemoteSource(NetworkFailure.Configuration())
        val repository = DefaultModeCatalogRepository(remote, cache, bundledAssetSource)

        val catalogs = repository.observeModeCatalogs().first()

        assertEquals(CatalogMode.entries, catalogs.map { it.mode })
        assertTrue(catalogs.all { it.source == ModeCatalogSource.OFFLINE_FALLBACK })
        assertEquals(30, catalogs.first { it.mode == CatalogMode.METRO }.locations.size)
        assertTrue(catalogs.first { it.mode == CatalogMode.FERRY }.locations.size >= 5)
        assertTrue(catalogs.first { it.mode == CatalogMode.COMMUTER_RAIL }.locations.size >= 20)
        assertTrue(catalogs.first { it.mode == CatalogMode.TRAM }.locations.size >= 20)
    }

    @Test
    fun remoteRefreshCachesInRoomAndSubsequentFreshReadsUseCache() = runTest {
        var now = 10_000L
        val cache = InMemoryModeCatalogApiCache()
        var remoteCalls = 0
        val remote = object : ModeCatalogRemoteSource {
            override suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog {
                remoteCalls++
                return sampleRemoteCatalog(mode, locationId = "HSL:remote-$remoteCalls")
            }
        }
        val repository = DefaultModeCatalogRepository(
            remoteSource = remote,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clockMillis = { now },
        )

        val firstFetch = repository.getModeCatalog(CatalogMode.METRO).getOrThrow()
        assertEquals(ModeCatalogSource.REMOTE, firstFetch.source)
        assertEquals(10_000L, firstFetch.updatedAtEpochMillis)

        now += MODE_CATALOG_FRESH_TTL_MILLIS - 1L
        val cachedFetch = repository.getModeCatalog(CatalogMode.METRO).getOrThrow()
        assertEquals(ModeCatalogSource.CACHE, cachedFetch.source)
        assertEquals(1, remoteCalls)

        val observedMetro = repository.observeModeCatalogs().first()
            .first { it.mode == CatalogMode.METRO }
        assertEquals(ModeCatalogSource.CACHE, observedMetro.source)
        assertEquals(listOf("HSL:remote-1"), observedMetro.locations.map { it.id })
    }

    @Test
    fun staleCacheBeyondThirtyDaysTriggersRemoteRefresh() = runTest {
        var now = 10_000L
        val cache = InMemoryModeCatalogApiCache()
        var remoteCalls = 0
        val remote = object : ModeCatalogRemoteSource {
            override suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog {
                remoteCalls++
                return sampleRemoteCatalog(mode, locationId = "HSL:v$remoteCalls")
            }
        }
        val repository = DefaultModeCatalogRepository(
            remoteSource = remote,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clockMillis = { now },
        )

        repository.getModeCatalog(CatalogMode.METRO).getOrThrow()
        now += MODE_CATALOG_FRESH_TTL_MILLIS

        val refreshed = repository.getModeCatalog(CatalogMode.METRO).getOrThrow()
        assertEquals(ModeCatalogSource.REMOTE, refreshed.source)
        assertEquals(listOf("HSL:v2"), refreshed.locations.map { it.id })
        assertEquals(2, remoteCalls)
    }

    @Test
    fun staleCacheOfAnyAgeIsServedWhenRemoteFails() = runTest {
        val now = 10_000L + MODE_CATALOG_FRESH_TTL_MILLIS * 5
        val cache = InMemoryModeCatalogApiCache()
        cache.replaceModeCatalog(
            catalogMode = CatalogMode.FERRY.name,
            locations = listOf(
                CachedModeCatalogLocation(
                    catalogMode = CatalogMode.FERRY.name,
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
        val repository = DefaultModeCatalogRepository(
            remoteSource = FailingModeCatalogRemoteSource(NetworkFailure.Transport(IllegalStateException())),
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clockMillis = { now },
        )

        val result = repository.getModeCatalog(CatalogMode.FERRY).getOrThrow()
        assertEquals(ModeCatalogSource.CACHE, result.source)
        assertEquals(listOf("HSL:1000201"), result.locations.map { it.id })
    }

    @Test
    fun missingApiKeyAlwaysServesBundledFallback() = runTest {
        val now = 10_000L + MODE_CATALOG_FRESH_TTL_MILLIS * 2
        val cache = InMemoryModeCatalogApiCache()
        cache.replaceModeCatalog(
            catalogMode = CatalogMode.FERRY.name,
            locations = listOf(
                CachedModeCatalogLocation(
                    catalogMode = CatalogMode.FERRY.name,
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
        val repository = DefaultModeCatalogRepository(
            remoteSource = FailingModeCatalogRemoteSource(NetworkFailure.Configuration()),
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clockMillis = { now },
        )

        val result = repository.getModeCatalog(CatalogMode.FERRY).getOrThrow()
        assertEquals(ModeCatalogSource.OFFLINE_FALLBACK, result.source)
        assertTrue(result.locations.size >= 5)
    }

    @Test
    fun failedForceRefreshFallsBackToExistingCacheWithoutClearingIt() = runTest {
        val cache = InMemoryModeCatalogApiCache()
        cache.replaceModeCatalog(
            catalogMode = CatalogMode.FERRY.name,
            locations = listOf(
                CachedModeCatalogLocation(
                    catalogMode = CatalogMode.FERRY.name,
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
        val repository = DefaultModeCatalogRepository(
            remoteSource = FailingModeCatalogRemoteSource(NetworkFailure.Transport(IllegalStateException())),
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clockMillis = { 5_000L },
        )

        val result = repository.getModeCatalog(CatalogMode.FERRY, forceRefresh = true).getOrThrow()
        assertEquals(ModeCatalogSource.CACHE, result.source)
        assertEquals(listOf("HSL:1000201"), result.locations.map { it.id })
    }

    @Test
    fun refreshAllModeCatalogsSkipsFreshModesByDefaultAndRefreshesWhenForced() = runTest {
        val now = 100_000L
        val cache = InMemoryModeCatalogApiCache()
        cache.replaceModeCatalog(
            catalogMode = CatalogMode.METRO.name,
            locations = listOf(
                CachedModeCatalogLocation(
                    catalogMode = CatalogMode.METRO.name,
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
        val fetchedModes = mutableListOf<NetworkCatalogMode>()
        val remote = object : ModeCatalogRemoteSource {
            override suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog {
                fetchedModes += mode
                return sampleRemoteCatalog(mode, locationId = "HSL:${mode.name}")
            }
        }
        val repository = DefaultModeCatalogRepository(
            remoteSource = remote,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clockMillis = { now },
        )

        val defaultRefresh = repository.refreshAllModeCatalogs().getOrThrow()
        assertEquals(CatalogMode.entries.size, defaultRefresh.size)
        assertEquals(
            setOf(NetworkCatalogMode.FERRY, NetworkCatalogMode.COMMUTER_RAIL, NetworkCatalogMode.TRAM),
            fetchedModes.toSet(),
        )

        fetchedModes.clear()
        repository.refreshAllModeCatalogs(forceRefresh = true).getOrThrow()
        assertEquals(NetworkCatalogMode.entries.toSet(), fetchedModes.toSet())
    }

    private fun sampleRemoteCatalog(
        mode: NetworkCatalogMode,
        locationId: String,
    ): NetworkModeCatalog = NetworkModeCatalog(
        mode = mode,
        locations = listOf(
            NetworkTransitLocation(
                id = locationId,
                name = "Rautatientori",
                latitude = 60.1712,
                longitude = 24.9414,
                kind = NetworkTransitLocationKind.STATION,
                modes = setOf(NetworkTransitMode.SUBWAY),
            ),
        ),
    )
}

private class FailingModeCatalogRemoteSource(
    private val failure: Throwable,
) : ModeCatalogRemoteSource {
    override suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog = throw failure
}

internal class InMemoryModeCatalogApiCache : ModeCatalogApiCache {
    private val state = MutableStateFlow<Map<String, List<CachedModeCatalogLocation>>>(emptyMap())

    override fun observeModeCatalogLocations(): Flow<Map<String, List<CachedModeCatalogLocation>>> = state

    override suspend fun getModeCatalogLocations(catalogMode: String): List<CachedModeCatalogLocation> =
        state.value[catalogMode].orEmpty()

    override suspend fun replaceModeCatalog(
        catalogMode: String,
        locations: List<CachedModeCatalogLocation>,
    ) {
        state.value = state.value + (catalogMode to locations)
    }
}
