package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomModeStopCatalogApiCacheTest {
    @Test
    fun modeStopCatalogApiCacheReplacesOnlyTargetMode() = runTest {
        val fakeDao = FakeModeStopCatalogCacheDao()
        val apiCache = RoomModeStopCatalogApiCache(fakeDao)

        val metro = listOf(
            CachedModeStopCatalogLocation(
                trackedMode = "METRO",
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
            CachedModeStopCatalogLocation(
                trackedMode = "FERRY",
                locationId = "HSL:1000201",
                name = "Suomenlinna",
                latitude = 60.1489,
                longitude = 24.9841,
                kind = "STOP",
                modes = setOf("FERRY"),
                updatedAtEpochMillis = 5_000L,
            ),
        )

        apiCache.replaceModeStopCatalog("METRO", metro)
        apiCache.replaceModeStopCatalog("FERRY", ferry)

        val updatedMetro = listOf(
            metro.single().copy(locationId = "HSL:1000001", name = "Rautatientori"),
        )
        apiCache.replaceModeStopCatalog("METRO", updatedMetro)

        assertEquals(updatedMetro, apiCache.getModeStopCatalogLocations("METRO"))
        assertEquals(ferry, apiCache.getModeStopCatalogLocations("FERRY"))
        assertEquals(
            mapOf("METRO" to updatedMetro, "FERRY" to ferry),
            apiCache.observeModeStopCatalogLocations().first(),
        )
    }
}

private class FakeModeStopCatalogCacheDao : ModeStopCatalogCacheDao {
    private val entries = MutableStateFlow<List<ModeStopCatalogCacheEntity>>(emptyList())

    override fun observeAllCatalogLocations(): Flow<List<ModeStopCatalogCacheEntity>> = entries

    override suspend fun getCatalogLocations(trackedMode: String): List<ModeStopCatalogCacheEntity> =
        entries.value.filter { it.trackedMode == trackedMode }

    override suspend fun deleteCatalogLocations(trackedMode: String) {
        entries.value = entries.value.filterNot { it.trackedMode == trackedMode }
    }

    override suspend fun insertCatalogLocations(entries: List<ModeStopCatalogCacheEntity>) {
        val incomingKeys = entries.mapTo(hashSetOf()) { it.trackedMode to it.locationId }
        this.entries.value =
            (this.entries.value.filterNot { (it.trackedMode to it.locationId) in incomingKeys } + entries)
                .sortedWith(
                    compareBy(
                        ModeStopCatalogCacheEntity::trackedMode,
                        ModeStopCatalogCacheEntity::name,
                        ModeStopCatalogCacheEntity::locationId,
                    ),
                )
    }
}
