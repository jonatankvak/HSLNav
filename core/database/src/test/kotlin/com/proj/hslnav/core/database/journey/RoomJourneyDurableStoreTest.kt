package com.proj.hslnav.core.database.journey

import com.proj.hslnav.core.database.journey.internal.JourneyDao
import com.proj.hslnav.core.database.journey.internal.JourneyEntity
import com.proj.hslnav.core.database.journey.internal.JourneyPathPointEntity
import com.proj.hslnav.core.database.journey.internal.JourneyRideEntity
import com.proj.hslnav.core.database.journey.internal.JourneyVisitedStopEntity
import com.proj.hslnav.core.database.journey.internal.JourneyWithDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomJourneyDurableStoreTest {
    @Test
    fun journeyDurableStorePreservesExactStopIdsParentStationOrderAndReset() = runTest {
        val fakeDao = FakeJourneyDao()
        val store = RoomJourneyDurableStore(fakeDao)

        val journey = StoredJourney(
            id = "journey-1",
            title = "Metro East to West",
            source = "SIMULATED",
            startedAtEpochMillis = 1_000L,
            finishedAtEpochMillis = 2_000L,
            visitedStops = listOf(
                StoredJourneyStop(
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
                StoredJourneyStop(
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
                StoredJourneyPathPoint(60.1689, 24.9317, 1_000L),
                StoredJourneyPathPoint(60.1712, 24.9414, 2_000L),
            ),
            rides = listOf(
                StoredJourneyRide(
                    mode = "METRO",
                    routeId = "HSL:31M1",
                    routeName = "M1",
                    directionId = 0,
                    tripId = "HSL:31M1_1",
                    serviceDate = "2026-12-27",
                    boardingStopId = "HSL:1020601",
                    boardedAtEpochMillis = 1_100L,
                    exitStopId = "HSL:1000001",
                    exitedAtEpochMillis = 1_500L,
                ),
                StoredJourneyRide(
                    mode = null,
                    routeId = null,
                    routeName = null,
                    directionId = null,
                    tripId = null,
                    serviceDate = null,
                    boardingStopId = "HSL:1000001",
                    boardedAtEpochMillis = 1_600L,
                    exitStopId = "HSL:1020601",
                    exitedAtEpochMillis = 1_900L,
                ),
            ),
        )

        store.saveAcceptedJourney(journey)

        val saved = store.getJourneyById("journey-1")
        assertEquals(journey, saved)
        assertEquals(listOf(journey), store.observeJourneys().first())

        store.resetAllJourneys()
        assertEquals(emptyList<StoredJourney>(), store.getJourneys())
        assertNull(store.getJourneyById("journey-1"))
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
        rows.value = (rows.value + JourneyWithDetails(journey, emptyList(), emptyList(), emptyList()))
            .sortedWith(
                compareBy(
                    { it.journey.startedAtEpochMillis },
                    { it.journey.finishedAtEpochMillis },
                    { it.journey.id },
                ),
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

    override suspend fun insertRides(rides: List<JourneyRideEntity>) {
        val journeyId = rides.first().journeyId
        rows.value = rows.value.map { row ->
            if (row.journey.id == journeyId) row.copy(rides = row.rides + rides) else row
        }
    }

    override suspend fun deleteAllJourneys() {
        rows.value = emptyList()
    }
}
