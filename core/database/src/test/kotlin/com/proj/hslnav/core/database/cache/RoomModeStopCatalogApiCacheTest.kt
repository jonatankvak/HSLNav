package com.proj.hslnav.core.database.cache

import android.database.SQLException
import com.proj.hslnav.core.database.InMemoryDatabaseRule
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RoomModeStopCatalogApiCacheTest {
    @get:Rule
    internal val database = InMemoryDatabaseRule()
    private val apiCache = RoomModeStopCatalogApiCache(database.room.modeStopCatalogCacheDao())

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
    fun observersSeeAReplacedCatalog() = runTest {
        val observed = apiCache.observeModeStopCatalogs().produceIn(backgroundScope)
        assertEquals(emptyMap<TrackedMode, ModeStopCatalog>(), observed.receive())

        val metro = catalog(TrackedMode.METRO, kamppi)
        apiCache.replaceModeStopCatalog(metro)

        assertEquals(mapOf(TrackedMode.METRO to metro.fromCache()), observed.receive())
    }

    @Test
    fun locationsAreSortedByNameAndThenById() = runTest {
        val sameName = kamppi.copy(id = "HSL:1000001")
        val laterName = kamppi.copy(id = "HSL:1000000", name = "Rautatientori")
        apiCache.replaceModeStopCatalog(catalog(TrackedMode.METRO, laterName, kamppi, sameName))

        val sorted = listOf(sameName, kamppi, laterName)
        assertEquals(sorted, apiCache.getModeStopCatalog(TrackedMode.METRO)?.locations)
        assertEquals(sorted, apiCache.observeModeStopCatalogs().first()[TrackedMode.METRO]?.locations)
    }

    @Test
    fun anEmptyCatalogRemovesTheMode() = runTest {
        apiCache.replaceModeStopCatalog(catalog(TrackedMode.METRO, kamppi))
        apiCache.replaceModeStopCatalog(catalog(TrackedMode.METRO))

        assertNull(apiCache.getModeStopCatalog(TrackedMode.METRO))
    }

    @Test
    fun aFailedReplacementKeepsTheOldCatalog() = runTest {
        val metro = catalog(TrackedMode.METRO, kamppi)
        apiCache.replaceModeStopCatalog(metro)
        database.failInsertsInto("mode_stop_catalog_locations")

        val failure = runCatching { apiCache.replaceModeStopCatalog(catalog(TrackedMode.METRO, suomenlinna)) }

        assertTrue("$failure", failure.exceptionOrNull() is SQLException)
        assertEquals(metro.fromCache(), apiCache.getModeStopCatalog(TrackedMode.METRO))
    }

    @Test
    fun rowsKeepTheFormatOfEarlierVersions() = runTest {
        apiCache.replaceModeStopCatalog(catalog(TrackedMode.METRO, kamppi))

        assertEquals(
            listOf(
                mapOf(
                    "trackedMode" to "METRO",
                    "locationId" to "HSL:1000002",
                    "name" to "Kamppi",
                    "latitude" to "60.1689",
                    "longitude" to "24.9317",
                    "kind" to "STATION",
                    "modesCsv" to "BUS,METRO",
                    "updatedAtEpochMillis" to "5000",
                ),
            ),
            database.rows("mode_stop_catalog_locations"),
        )
    }

    @Test
    fun unknownNamesFallBackAndTheNewestRowGivesTheTime() = runTest {
        database.execute(
            "INSERT INTO mode_stop_catalog_locations (trackedMode, locationId, name, latitude, longitude, kind, " +
                "modesCsv, updatedAtEpochMillis) VALUES " +
                "('FERRY', 'HSL:1', 'A', 60.1, 24.9, 'STOP', 'FERRY', 4000), " +
                "('FERRY', 'HSL:2', 'B', 60.1, 24.9, 'PIER', 'HOVERCRAFT', 6000), " +
                "('HOVERCRAFT', 'HSL:1', 'A', 60.1, 24.9, 'STOP', 'FERRY', 4000)",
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
