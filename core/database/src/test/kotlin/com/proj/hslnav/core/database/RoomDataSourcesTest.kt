package com.proj.hslnav.core.database

import com.proj.hslnav.core.database.internal.JourneyDao
import com.proj.hslnav.core.database.internal.JourneyEntity
import com.proj.hslnav.core.database.internal.JourneyPathPointEntity
import com.proj.hslnav.core.database.internal.JourneyVisitedStopEntity
import com.proj.hslnav.core.database.internal.JourneyWithDetails
import com.proj.hslnav.core.database.internal.ModeCatalogDao
import com.proj.hslnav.core.database.internal.ModeCatalogLocationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomDataSourcesTest {
    @Test
    fun journeyLocalDataSourcePreservesExactStopIdsParentStationOrderAndReset() = runTest {
        val fakeDao = FakeJourneyDao()
        val dataSource = RoomJourneyLocalDataSource(fakeDao)

        val journey = DatabaseJourney(
            id = "journey-1",
            title = "Metro East to West",
            source = "SIMULATED",
            startedAtEpochMillis = 1_000L,
            finishedAtEpochMillis = 2_000L,
            visitedStops = listOf(
                DatabaseJourneyStop(
                    stopId = "HSL:1020601",
                    stopName = "Kamppi (M) platform 1",
                    stopLatitude = 60.1689,
                    stopLongitude = 24.9317,
                    stopKind = "STOP",
                    modes = setOf("METRO", "BUS"),
                    visitedAtEpochMillis = 1_100L,
                    parentStationId = "HSL:1000002",
                    parentStationName = "Kamppi",
                    parentStationLatitude = 60.1689,
                    parentStationLongitude = 24.9317,
                ),
                DatabaseJourneyStop(
                    stopId = "HSL:1000001",
                    stopName = "Rautatientori",
                    stopLatitude = 60.1712,
                    stopLongitude = 24.9414,
                    stopKind = "STATION",
                    modes = setOf("METRO"),
                    visitedAtEpochMillis = 1_500L,
                ),
            ),
            pathPoints = listOf(
                DatabaseJourneyPathPoint(60.1689, 24.9317, 1_000L),
                DatabaseJourneyPathPoint(60.1712, 24.9414, 2_000L),
            ),
        )

        dataSource.saveAcceptedJourney(journey)

        val saved = dataSource.getJourneyById("journey-1")
        assertEquals(journey, saved)
        assertEquals(listOf(journey), dataSource.observeJourneys().first())

        dataSource.resetAllJourneys()
        assertEquals(emptyList<DatabaseJourney>(), dataSource.getJourneys())
        assertNull(dataSource.getJourneyById("journey-1"))
    }

    @Test
    fun modeCatalogLocalDataSourceReplacesOnlyTargetMode() = runTest {
        val fakeDao = FakeModeCatalogDao()
        val dataSource = RoomModeCatalogLocalDataSource(fakeDao)

        val metro = listOf(
            DatabaseModeCatalogLocation(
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
            DatabaseModeCatalogLocation(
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

        dataSource.replaceModeCatalog("METRO", metro)
        dataSource.replaceModeCatalog("FERRY", ferry)

        val updatedMetro = listOf(
            metro.single().copy(locationId = "HSL:1000001", name = "Rautatientori"),
        )
        dataSource.replaceModeCatalog("METRO", updatedMetro)

        assertEquals(updatedMetro, dataSource.getModeCatalogLocations("METRO"))
        assertEquals(ferry, dataSource.getModeCatalogLocations("FERRY"))
        assertEquals(
            mapOf("METRO" to updatedMetro, "FERRY" to ferry),
            dataSource.observeModeCatalogLocations().first(),
        )
    }
}

private class FakeJourneyDao : JourneyDao {
    private val rows = MutableStateFlow<List<JourneyWithDetails>>(emptyList())

    override fun observeJourneys(): Flow<List<JourneyWithDetails>> = rows

    override suspend fun getJourneys(): List<JourneyWithDetails> = rows.value

    override suspend fun getJourneyById(id: String): JourneyWithDetails? =
        rows.value.firstOrNull { it.journey.id == id }

    override suspend fun insertJourney(journey: JourneyEntity) {
        check(rows.value.none { it.journey.id == journey.id }) { "Duplicate journey ID ${journey.id}" }
        rows.value = (rows.value + JourneyWithDetails(journey, emptyList(), emptyList()))
            .sortedWith(
                compareBy({
                    it.journey.startedAtEpochMillis
                }, { it.journey.finishedAtEpochMillis }, { it.journey.id }),
            )
    }

    override suspend fun insertVisitedStops(stops: List<JourneyVisitedStopEntity>) {
        val journeyId = stops.first().journeyId
        rows.value = rows.value.map { row ->
            if (row.journey.id == journeyId) row.copy(visitedStops = row.visitedStops + stops) else row
        }
    }

    override suspend fun insertPathPoints(points: List<JourneyPathPointEntity>) {
        val journeyId = points.first().journeyId
        rows.value = rows.value.map { row ->
            if (row.journey.id == journeyId) row.copy(pathPoints = row.pathPoints + points) else row
        }
    }

    override suspend fun deleteAllJourneys() {
        rows.value = emptyList()
    }
}

private class FakeModeCatalogDao : ModeCatalogDao {
    private val entries = MutableStateFlow<List<ModeCatalogLocationEntity>>(emptyList())

    override fun observeAllCatalogLocations(): Flow<List<ModeCatalogLocationEntity>> = entries

    override suspend fun getCatalogLocations(catalogMode: String): List<ModeCatalogLocationEntity> =
        entries.value.filter { it.catalogMode == catalogMode }

    override suspend fun deleteCatalogLocations(catalogMode: String) {
        entries.value = entries.value.filterNot { it.catalogMode == catalogMode }
    }

    override suspend fun insertCatalogLocations(entries: List<ModeCatalogLocationEntity>) {
        val incomingKeys = entries.mapTo(hashSetOf()) { it.catalogMode to it.locationId }
        this.entries.value =
            (this.entries.value.filterNot { (it.catalogMode to it.locationId) in incomingKeys } + entries)
                .sortedWith(
                    compareBy(
                        ModeCatalogLocationEntity::catalogMode,
                        ModeCatalogLocationEntity::name,
                        ModeCatalogLocationEntity::locationId,
                    ),
                )
    }
}
