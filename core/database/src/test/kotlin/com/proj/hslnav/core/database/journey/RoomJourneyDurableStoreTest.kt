package com.proj.hslnav.core.database.journey

import com.proj.hslnav.core.database.journey.internal.JourneyDao
import com.proj.hslnav.core.database.journey.internal.JourneyEntity
import com.proj.hslnav.core.database.journey.internal.JourneyPathPointEntity
import com.proj.hslnav.core.database.journey.internal.JourneyRideEntity
import com.proj.hslnav.core.database.journey.internal.JourneyVisitedStopEntity
import com.proj.hslnav.core.database.journey.internal.JourneyWithDetails
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomJourneyDurableStoreTest {
    private val dao = FakeJourneyDao()
    private val store = RoomJourneyDurableStore(dao)

    private val journey = Journey(
        id = "journey-1",
        title = "Metro East to West",
        source = JourneySource.SIMULATED,
        startedAtEpochMillis = 1_000L,
        finishedAtEpochMillis = 2_000L,
        visitedStops = listOf(
            JourneyVisitedStop(
                stopId = "HSL:1020601",
                stopName = "Kamppi (M) platform 1",
                stopPosition = GeoPoint(60.1689, 24.9317),
                stopKind = TransitLocationKind.STOP,
                modes = setOf(TransitMode.METRO, TransitMode.BUS),
                visitedAtEpochMillis = 1_100L,
                parentStationId = "HSL:1000002",
                parentStationName = "Kamppi",
                parentStationPosition = GeoPoint(60.1690, 24.9318),
            ),
            JourneyVisitedStop(
                stopId = "HSL:1000001",
                stopName = "Rautatientori",
                stopPosition = GeoPoint(60.1712, 24.9414),
                stopKind = TransitLocationKind.STATION,
                modes = setOf(TransitMode.METRO),
                visitedAtEpochMillis = 1_500L,
            ),
        ),
        path = listOf(
            JourneyPathPoint(GeoPoint(60.1689, 24.9317), 1_000L),
            JourneyPathPoint(GeoPoint(60.1712, 24.9414), 2_000L),
        ),
        rides = listOf(
            JourneyRide(
                vehicle = JourneyRideVehicle(
                    mode = TransitMode.METRO,
                    routeId = "HSL:31M1",
                    routeName = "M1",
                    directionId = 0,
                    tripId = "HSL:31M1_1",
                    serviceDate = LocalDate.of(2026, 12, 27),
                ),
                boardingStopId = "HSL:1020601",
                boardedAtEpochMillis = 1_100L,
                exitStopId = "HSL:1000001",
                exitedAtEpochMillis = 1_500L,
            ),
            rideWithoutVehicle(TransitMode.TRAM),
            rideWithoutVehicle(mode = null),
        ),
    )

    @Test
    fun journeyDurableStorePreservesExactStopIdsParentStationOrderAndReset() = runTest {
        store.saveAcceptedJourney(journey)

        assertEquals(journey, store.getJourneyById("journey-1"))
        assertEquals(listOf(journey), store.observeJourneys().first())

        store.resetAllJourneys()
        assertEquals(emptyList<Journey>(), store.getJourneys())
        assertNull(store.getJourneyById("journey-1"))
    }

    @Test
    fun rowsKeepTheFormatOfEarlierVersions() = runTest {
        store.saveAcceptedJourney(journey)

        val rows = checkNotNull(dao.getJourneyById("journey-1"))
        assertEquals(JourneyEntity("journey-1", "Metro East to West", "SIMULATED", 1_000L, 2_000L), rows.journey)
        assertEquals(
            JourneyVisitedStopEntity(
                journeyId = "journey-1",
                sequenceIndex = 0,
                stopId = "HSL:1020601",
                stopName = "Kamppi (M) platform 1",
                stopLatitude = 60.1689,
                stopLongitude = 24.9317,
                stopKind = "STOP",
                modesCsv = "BUS,METRO",
                visitedAtEpochMillis = 1_100L,
                parentStationId = "HSL:1000002",
                parentStationName = "Kamppi",
                parentStationLatitude = 60.1690,
                parentStationLongitude = 24.9318,
            ),
            rows.visitedStops.first(),
        )
        assertEquals(
            JourneyPathPointEntity(
                journeyId = "journey-1",
                sequenceIndex = 1,
                latitude = 60.1712,
                longitude = 24.9414,
                recordedAtEpochMillis = 2_000L,
            ),
            rows.pathPoints.last(),
        )
        assertEquals(
            JourneyRideEntity(
                journeyId = "journey-1",
                sequenceIndex = 0,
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
            rows.rides.first(),
        )
        assertEquals(listOf("METRO", "TRAM", null), rows.rides.map { it.mode })
    }

    @Test
    fun unknownNamesAndIncompleteStationsNeverHideAJourney() = runTest {
        store.saveAcceptedJourney(journey)
        dao.change { row ->
            row.copy(
                journey = row.journey.copy(source = "TELEPORT"),
                visitedStops = row.visitedStops.reversed().map {
                    it.copy(stopKind = "PIER", modesCsv = "HOVERCRAFT, METRO", parentStationLatitude = null)
                },
                rides = row.rides.map { it.copy(mode = "HOVERCRAFT") },
            )
        }

        val saved = checkNotNull(store.getJourneyById("journey-1"))

        assertEquals(JourneySource.LIVE_GPS, saved.source)
        assertEquals(listOf("HSL:1020601", "HSL:1000001"), saved.visitedStops.map { it.stopId })
        val stop = saved.visitedStops.first()
        assertEquals(TransitLocationKind.STOP, stop.stopKind)
        assertEquals(setOf(TransitMode.METRO), stop.modes)
        assertEquals(
            listOf(null, null, null),
            listOf(stop.parentStationId, stop.parentStationName, stop.parentStationPosition),
        )
        assertTrue(saved.rides.all { it.vehicle == null && it.mode == null })
    }

    private fun rideWithoutVehicle(mode: TransitMode?) = JourneyRide(
        vehicle = null,
        boardingStopId = "HSL:1000001",
        boardedAtEpochMillis = 1_600L,
        exitStopId = "HSL:1020601",
        exitedAtEpochMillis = 1_900L,
        mode = mode,
    )
}

private class FakeJourneyDao : JourneyDao {
    private val rows = MutableStateFlow<List<JourneyWithDetails>>(emptyList())

    fun change(block: (JourneyWithDetails) -> JourneyWithDetails) {
        rows.value = rows.value.map(block)
    }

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
