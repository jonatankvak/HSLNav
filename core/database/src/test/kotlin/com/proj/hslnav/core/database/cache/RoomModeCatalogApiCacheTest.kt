package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.cache.internal.ModeCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.ModeCatalogCacheEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomModeCatalogApiCacheTest {
    @Test
    fun modeCatalogApiCacheReplacesOnlyTargetMode() = runTest {
        val fakeDao = FakeModeCatalogCacheDao()
        val apiCache = RoomModeCatalogApiCache(fakeDao)

        val metro = listOf(
            CachedModeCatalogLocation(
                catalogMode = "METRO",
                locationId = "HSL:1000002",
                name = "Kamppi",
                latitude = 60.1689,
                longitude = 24.9317,
                kind = "STATION",
                modes = setOf("METRO"),
                updatedAtEpochMillis = 5_000L,
            ),
        )
        val ferry = listOf(
            CachedModeCatalogLocation(
                catalogMode = "FERRY",
                locationId = "HSL:1000201",
                name = "Suomenlinna",
                latitude = 60.1489,
                longitude = 24.9841,
                kind = "STOP",
                modes = setOf("FERRY"),
                updatedAtEpochMillis = 5_000L,
            ),
        )

        apiCache.replaceModeCatalog("METRO", metro)
        apiCache.replaceModeCatalog("FERRY", ferry)

        val updatedMetro = listOf(
            metro.single().copy(locationId = "HSL:1000001", name = "Rautatientori"),
        )
        apiCache.replaceModeCatalog("METRO", updatedMetro)

        assertEquals(updatedMetro, apiCache.getModeCatalogLocations("METRO"))
        assertEquals(ferry, apiCache.getModeCatalogLocations("FERRY"))
        assertEquals(
            mapOf("METRO" to updatedMetro, "FERRY" to ferry),
            apiCache.observeModeCatalogLocations().first(),
        )
    }
}

private class FakeModeCatalogCacheDao : ModeCatalogCacheDao {
    private val entries = MutableStateFlow<List<ModeCatalogCacheEntity>>(emptyList())

    override fun observeAllCatalogLocations(): Flow<List<ModeCatalogCacheEntity>> = entries

    override suspend fun getCatalogLocations(catalogMode: String): List<ModeCatalogCacheEntity> =
        entries.value.filter { it.catalogMode == catalogMode }

    override suspend fun deleteCatalogLocations(catalogMode: String) {
        entries.value = entries.value.filterNot { it.catalogMode == catalogMode }
    }

    override suspend fun insertCatalogLocations(entries: List<ModeCatalogCacheEntity>) {
        val incomingKeys = entries.mapTo(hashSetOf()) { it.catalogMode to it.locationId }
        this.entries.value =
            (this.entries.value.filterNot { (it.catalogMode to it.locationId) in incomingKeys } + entries)
                .sortedWith(
                    compareBy(
                        ModeCatalogCacheEntity::catalogMode,
                        ModeCatalogCacheEntity::name,
                        ModeCatalogCacheEntity::locationId,
                    ),
                )
    }
}
