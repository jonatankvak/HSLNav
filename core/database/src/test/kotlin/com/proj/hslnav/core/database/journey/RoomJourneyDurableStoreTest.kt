package com.proj.hslnav.core.database.journey

import android.database.SQLException
import com.proj.hslnav.core.database.InMemoryDatabaseRule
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RoomJourneyDurableStoreTest {
    @get:Rule
    internal val database = InMemoryDatabaseRule()
    private val store = RoomJourneyDurableStore(database.room.journeyDao())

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
    fun observersSeeSavedJourneysInChronologicalOrder() = runTest {
        val observed = store.observeJourneys().produceIn(backgroundScope)
        assertEquals(emptyList<Journey>(), observed.receive())

        store.saveAcceptedJourney(journey)
        assertEquals(listOf(journey), observed.receive())

        val sameStart = journey.copy(id = "journey-0")
        val earlierFinish = journey.copy(id = "journey-2", finishedAtEpochMillis = 1_950L)
        val earlierStart = journey.copy(id = "journey-3", startedAtEpochMillis = 500L)
        listOf(sameStart, earlierFinish, earlierStart).forEach { store.saveAcceptedJourney(it) }

        assertEquals(listOf(earlierStart, earlierFinish, sameStart, journey), store.getJourneys())
        assertEquals(store.getJourneys(), store.observeJourneys().first())
    }

    @Test
    fun resettingDeletesEverythingThatBelongsToAJourney() = runTest {
        store.saveAcceptedJourney(journey)
        assertEquals(listOf(1, 2, 2, 3), rowCounts())

        store.resetAllJourneys()

        assertEquals(listOf(0, 0, 0, 0), rowCounts())
    }

    @Test
    fun anAcceptedJourneyIsNeverOverwritten() = runTest {
        store.saveAcceptedJourney(journey)

        val failure = runCatching { store.saveAcceptedJourney(journey.copy(title = "Changed")) }

        assertTrue("$failure", failure.exceptionOrNull() is SQLException)
        assertEquals(listOf(journey), store.getJourneys())
        assertEquals(listOf(1, 2, 2, 3), rowCounts())
    }

    @Test
    fun aJourneyThatCannotBeSavedCompletelyIsNotSavedAtAll() = runTest {
        database.failInsertsInto("journey_rides")

        val failure = runCatching { store.saveAcceptedJourney(journey) }

        assertTrue("$failure", failure.exceptionOrNull() is SQLException)
        assertEquals(listOf(0, 0, 0, 0), rowCounts())
    }

    @Test
    fun rowsKeepTheFormatOfEarlierVersions() = runTest {
        store.saveAcceptedJourney(journey)

        assertEquals(
            listOf(
                mapOf(
                    "id" to "journey-1",
                    "title" to "Metro East to West",
                    "source" to "SIMULATED",
                    "startedAtEpochMillis" to "1000",
                    "finishedAtEpochMillis" to "2000",
                ),
            ),
            database.rows("journeys"),
        )
        assertEquals(
            mapOf(
                "journeyId" to "journey-1",
                "sequenceIndex" to "0",
                "stopId" to "HSL:1020601",
                "stopName" to "Kamppi (M) platform 1",
                "stopLatitude" to "60.1689",
                "stopLongitude" to "24.9317",
                "stopKind" to "STOP",
                "modesCsv" to "BUS,METRO",
                "visitedAtEpochMillis" to "1100",
                "parentStationId" to "HSL:1000002",
                "parentStationName" to "Kamppi",
                "parentStationLatitude" to "60.169",
                "parentStationLongitude" to "24.9318",
            ),
            database.rows("journey_visited_stops").first(),
        )
        assertEquals(
            mapOf(
                "journeyId" to "journey-1",
                "sequenceIndex" to "1",
                "latitude" to "60.1712",
                "longitude" to "24.9414",
                "recordedAtEpochMillis" to "2000",
            ),
            database.rows("journey_path_points").last(),
        )
        val rides = database.rows("journey_rides")
        assertEquals(
            mapOf(
                "journeyId" to "journey-1",
                "sequenceIndex" to "0",
                "mode" to "METRO",
                "routeId" to "HSL:31M1",
                "routeName" to "M1",
                "directionId" to "0",
                "tripId" to "HSL:31M1_1",
                "serviceDate" to "2026-12-27",
                "boardingStopId" to "HSL:1020601",
                "boardedAtEpochMillis" to "1100",
                "exitStopId" to "HSL:1000001",
                "exitedAtEpochMillis" to "1500",
            ),
            rides.first(),
        )
        assertEquals(listOf("METRO", "TRAM", null), rides.map { it["mode"] })
    }

    @Test
    fun unknownNamesAndIncompleteStationsNeverHideAJourney() = runTest {
        store.saveAcceptedJourney(journey)
        database.execute("UPDATE journeys SET source = 'TELEPORT'")
        database.execute(
            "UPDATE journey_visited_stops SET stopKind = 'PIER', modesCsv = 'HOVERCRAFT, METRO', " +
                "parentStationLatitude = NULL",
        )
        database.execute("UPDATE journey_rides SET mode = 'HOVERCRAFT'")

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

    @Test
    fun theSequenceDecidesTheOrderAndNotTheRows() = runTest {
        store.saveAcceptedJourney(journey)
        listOf("journey_visited_stops", "journey_path_points", "journey_rides").forEach { table ->
            database.execute("UPDATE $table SET sequenceIndex = -sequenceIndex")
        }

        val saved = checkNotNull(store.getJourneyById("journey-1"))

        assertEquals(journey.visitedStops.reversed(), saved.visitedStops)
        assertEquals(journey.path.reversed(), saved.path)
        assertEquals(journey.rides.reversed(), saved.rides)
    }

    private suspend fun rowCounts(): List<Int> =
        listOf("journeys", "journey_visited_stops", "journey_path_points", "journey_rides")
            .map { database.rows(it).size }

    private fun rideWithoutVehicle(mode: TransitMode?) = JourneyRide(
        vehicle = null,
        boardingStopId = "HSL:1000001",
        boardedAtEpochMillis = 1_600L,
        exitStopId = "HSL:1020601",
        exitedAtEpochMillis = 1_900L,
        mode = mode,
    )
}
