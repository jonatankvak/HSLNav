package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheEntity
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomModeStopCatalogApiCacheTest {
    private val dao = FakeModeStopCatalogCacheDao()
    private val apiCache = RoomModeStopCatalogApiCache(dao)

    private val kamppi = TransitLocation(
        id = "HSL:1000002",
        name = "Kamppi",
        position = GeoPoint(60.1689, 24.9317),
        kind = TransitLocationKind.STATION,
        modes = setOf(TransitMode.METRO, TransitMode.BUS),
    )
    private val suomenlinna = TransitLocation(
        id = "HSL:1000201",
        name = "Suomenlinna",
        position = GeoPoint(60.1489, 24.9841),
        kind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.FERRY),
    )

    @Test
    fun replacingACatalogLeavesTheOtherModesAsTheyAre() = runTest {
        val metro = catalog(TrackedMode.METRO, kamppi)
        val ferry = catalog(TrackedMode.FERRY, suomenlinna)
        apiCache.replaceModeStopCatalog(metro)
        apiCache.replaceModeStopCatalog(ferry)

        val updatedMetro = catalog(TrackedMode.METRO, kamppi.copy(id = "HSL:1000001", name = "Rautatientori"))
        apiCache.replaceModeStopCatalog(updatedMetro)

        assertEquals(updatedMetro.fromCache(), apiCache.getModeStopCatalog(TrackedMode.METRO))
        assertEquals(ferry.fromCache(), apiCache.getModeStopCatalog(TrackedMode.FERRY))
        assertNull(apiCache.getModeStopCatalog(TrackedMode.TRAM))
        assertEquals(
            mapOf(TrackedMode.METRO to updatedMetro.fromCache(), TrackedMode.FERRY to ferry.fromCache()),
            apiCache.observeModeStopCatalogs().first(),
        )
    }

    @Test
    fun rowsKeepTheFormatOfEarlierVersions() = runTest {
        apiCache.replaceModeStopCatalog(catalog(TrackedMode.METRO, kamppi))

        assertEquals(
            listOf(
                ModeStopCatalogCacheEntity(
                    trackedMode = "METRO",
                    locationId = "HSL:1000002",
                    name = "Kamppi",
                    latitude = 60.1689,
                    longitude = 24.9317,
                    kind = "STATION",
                    modesCsv = "BUS,METRO",
                    updatedAtEpochMillis = 5_000L,
                ),
            ),
            dao.getCatalogLocations("METRO"),
        )
    }

    @Test
    fun unknownNamesFallBackAndTheNewestRowGivesTheTime() = runTest {
        val known = ModeStopCatalogCacheEntity("FERRY", "HSL:1", "A", 60.1, 24.9, "STOP", "FERRY", 4_000L)
        val unknown = known.copy(locationId = "HSL:2", name = "B", kind = "PIER", modesCsv = "HOVERCRAFT")
        dao.insertCatalogLocations(
            listOf(known, unknown.copy(updatedAtEpochMillis = 6_000L), known.copy(trackedMode = "HOVERCRAFT")),
        )

        val ferry = checkNotNull(apiCache.getModeStopCatalog(TrackedMode.FERRY))

        assertEquals(6_000L, ferry.updatedAtEpochMillis)
        assertEquals(TransitLocationKind.STOP, ferry.locations.last().kind)
        assertEquals(setOf(TransitMode.FERRY), ferry.locations.last().modes)
        assertEquals(mapOf(TrackedMode.FERRY to ferry), apiCache.observeModeStopCatalogs().first())
    }

    private fun catalog(mode: TrackedMode, vararg locations: TransitLocation) = ModeStopCatalog(
        mode = mode,
        locations = locations.toList(),
        updatedAtEpochMillis = 5_000L,
        source = ModeStopCatalogSource.REMOTE,
    )

    private fun ModeStopCatalog.fromCache() = copy(source = ModeStopCatalogSource.CACHE)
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
