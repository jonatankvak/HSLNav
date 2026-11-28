package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.database.DatabaseModeCatalogLocation
import com.proj.hslnav.core.database.ModeCatalogLocalDataSource
import com.proj.hslnav.core.model.CatalogMode
import com.proj.hslnav.core.model.ModeCatalogSource
import com.proj.hslnav.core.network.ModeCatalogDataSource
import com.proj.hslnav.core.network.NetworkCatalogMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkModeCatalog
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultModeCatalogRepositoryTest {
    private val offlineLoader = OfflineModeCatalogLoader()

    @Test
    fun emitsBundledOfflineFallbackForAllFourCatalogModesWhenCacheIsEmpty() = runTest {
        val local = InMemoryModeCatalogLocalDataSource()
        val remote = FailingModeCatalogDataSource(NetworkFailure.Configuration())
        val repository = DefaultModeCatalogRepository(remote, local, offlineLoader)

        val catalogs = repository.observeModeCatalogs().first()

        assertEquals(CatalogMode.entries, catalogs.map { it.mode })
        assertTrue(catalogs.all { it.source == ModeCatalogSource.OFFLINE_FALLBACK })
        assertEquals(30, catalogs.first { it.mode == CatalogMode.METRO }.locations.size)
        assertTrue(catalogs.first { it.mode == CatalogMode.FERRY }.locations.size >= 5)
        assertTrue(catalogs.first { it.mode == CatalogMode.COMMUTER_RAIL }.locations.size >= 20)
        assertTrue(catalogs.first { it.mode == CatalogMode.TRAM }.locations.size >= 20)
    }

    @Test
    fun remoteRefreshCachesInRoomAndSubsequentReadsUseCache() = runTest {
        val local = InMemoryModeCatalogLocalDataSource()
        var remoteCalls = 0
        val remote = object : ModeCatalogDataSource {
            override suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog {
                remoteCalls++
                return NetworkModeCatalog(
                    mode = mode,
                    locations = listOf(
                        NetworkTransitLocation(
                            id = "HSL:1000001",
                            name = "Rautatientori",
                            latitude = 60.1712,
                            longitude = 24.9414,
                            kind = NetworkTransitLocationKind.STATION,
                            modes = setOf(NetworkTransitMode.SUBWAY),
                        ),
                    ),
                )
            }
        }
        val repository = DefaultModeCatalogRepository(
            remoteDataSource = remote,
            localDataSource = local,
            offlineLoader = offlineLoader,
            clockMillis = { 9_000L },
        )

        val firstFetch = repository.getModeCatalog(CatalogMode.METRO).getOrThrow()
        assertEquals(ModeCatalogSource.REMOTE, firstFetch.source)
        assertEquals(1, firstFetch.locations.size)
        assertEquals(9_000L, firstFetch.updatedAtEpochMillis)

        val cachedFetch = repository.getModeCatalog(CatalogMode.METRO).getOrThrow()
        assertEquals(ModeCatalogSource.CACHE, cachedFetch.source)
        assertEquals(1, remoteCalls)

        val observedMetro = repository.observeModeCatalogs().first()
            .first { it.mode == CatalogMode.METRO }
        assertEquals(ModeCatalogSource.CACHE, observedMetro.source)
        assertEquals(listOf("HSL:1000001"), observedMetro.locations.map { it.id })
    }

    @Test
    fun failedForceRefreshFallsBackToExistingCacheWithoutClearingIt() = runTest {
        val local = InMemoryModeCatalogLocalDataSource()
        local.replaceModeCatalog(
            catalogMode = CatalogMode.FERRY.name,
            locations = listOf(
                DatabaseModeCatalogLocation(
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
            remoteDataSource = FailingModeCatalogDataSource(NetworkFailure.Transport(IllegalStateException())),
            localDataSource = local,
            offlineLoader = offlineLoader,
        )

        val result = repository.getModeCatalog(CatalogMode.FERRY, forceRefresh = true).getOrThrow()
        assertEquals(ModeCatalogSource.CACHE, result.source)
        assertEquals(listOf("HSL:1000201"), result.locations.map { it.id })
    }
}

private class FailingModeCatalogDataSource(
    private val failure: Throwable,
) : ModeCatalogDataSource {
    override suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog = throw failure
}

internal class InMemoryModeCatalogLocalDataSource : ModeCatalogLocalDataSource {
    private val state = MutableStateFlow<Map<String, List<DatabaseModeCatalogLocation>>>(emptyMap())

    override fun observeModeCatalogLocations(): Flow<Map<String, List<DatabaseModeCatalogLocation>>> = state

    override suspend fun getModeCatalogLocations(catalogMode: String): List<DatabaseModeCatalogLocation> =
        state.value[catalogMode].orEmpty()

    override suspend fun replaceModeCatalog(
        catalogMode: String,
        locations: List<DatabaseModeCatalogLocation>,
    ) {
        state.value = state.value + (catalogMode to locations)
    }
}
