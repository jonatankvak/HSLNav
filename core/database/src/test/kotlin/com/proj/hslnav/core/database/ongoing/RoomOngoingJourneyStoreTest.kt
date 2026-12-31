package com.proj.hslnav.core.database.ongoing

import android.database.SQLException
import com.proj.hslnav.core.database.InMemoryDatabaseRule
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleAnswer
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RoomOngoingJourneyStoreTest {
    @get:Rule
    val database = InMemoryDatabaseRule()
    private val store = database.ongoingJourney

    private val fixes = listOf(
        PlayerFix(GeoPoint(60.1689, 24.9317), 8f, 1_000L, isFake = false),
        PlayerFix(GeoPoint(60.1690, 24.9320), 9f, 6_000L, isFake = true),
    )
    private val trip = VehicleTrip(
        id = "HSL:1004_1",
        serviceDate = LocalDate.of(2026, 12, 27),
        stops = listOf(
            VehicleTripStop(
                location = location("HSL:1", TransitLocationKind.STOP),
                parentStation = location("HSL:S1", TransitLocationKind.STATION),
            ),
            VehicleTripStop(location("HSL:2", TransitLocationKind.STOP), parentStation = null),
        ),
    )
    private val sighting = LiveVehicle(
        id = LiveVehicleId(40, 446),
        mode = TransitMode.TRAM,
        routeId = "HSL:1004",
        routeName = "4",
        directionId = 1,
        position = GeoPoint(60.17, 24.94),
        positionSource = VehiclePositionSource.GPS,
        positionAtEpochMillis = 2_000L,
        currentStopId = "HSL:1",
        nextStopId = null,
        trip = trip,
    )
    private val chosen = VehicleAnswer(
        rideStartedAtEpochMillis = 1_000L,
        offered = listOf(listOf(LiveVehicleId(40, 447), LiveVehicleId(40, 446)), listOf(LiveVehicleId(90, 12))),
        chosen = listOf(LiveVehicleId(40, 447), LiveVehicleId(40, 446)),
    )
    private val otherChosen = chosen.copy(rideStartedAtEpochMillis = 2_000L, chosen = listOf(LiveVehicleId(90, 12)))
    private val notSure = chosen.copy(rideStartedAtEpochMillis = 3_000L, chosen = emptyList())
    private val outcome = OngoingJourneyOutcome(
        acceptedJourneyId = "live",
        rejected = listOf(
            RejectedRide(
                vehicle = RideVehicle(
                    id = LiveVehicleId(40, 446),
                    mode = TransitMode.TRAM,
                    routeId = "HSL:1004",
                    routeName = "4",
                    directionId = 1,
                    tripId = "HSL:1004_1",
                    serviceDate = LocalDate.of(2026, 12, 27),
                ),
                reason = RideRejectionReason.NOT_LEFT_AT_STOP,
                startedAtEpochMillis = 1_000L,
                endedAtEpochMillis = 2_000L,
            ),
            RejectedRide(null, RideRejectionReason.NO_MATCHING_VEHICLE, 3_000L, 4_000L),
        ),
    )
    private val nothingFound = OngoingJourneyOutcome(null, emptyList())

    @Test
    fun aNewJourneyHasOnlyItsStart() = runTest {
        assertNull(store.load())

        store.create("live", startedAtEpochMillis = 1_000L)

        assertEquals(SavedOngoingJourney("live", startedAtEpochMillis = 1_000L), store.load())
    }

    @Test
    fun everythingSavedIsLoadedAgainInTheSameOrder() = runTest {
        val withoutTrip = sighting.copy(trip = null, positionAtEpochMillis = 1_500L)

        store.create("live", startedAtEpochMillis = 1_000L)
        store.append("live", fixes.take(1), listOf(withoutTrip), emptyList())
        store.append("live", fixes.drop(1), listOf(sighting), listOf(trip))
        store.append("live", emptyList(), emptyList(), listOf(trip))
        store.replaceOfflinePeriods("live", listOf(OfflinePeriod(3_000L, null)))
        store.replaceOfflinePeriods("live", listOf(OfflinePeriod(3_000L, 4_000L), OfflinePeriod(5_000L, null)))
        listOf(chosen, otherChosen, notSure).forEach { store.addAnswer("live", it) }
        store.update("live", finishedAtEpochMillis = 9_000L, outcome = outcome)
        // Room does not promise an order, so the store has to sort the rows itself.
        database.execute("PRAGMA reverse_unordered_selects = ON")

        assertEquals(
            SavedOngoingJourney(
                id = "live",
                startedAtEpochMillis = 1_000L,
                finishedAtEpochMillis = 9_000L,
                outcome = outcome,
                fixes = fixes,
                sightings = listOf(withoutTrip, sighting),
                offlinePeriods = listOf(OfflinePeriod(3_000L, 4_000L), OfflinePeriod(5_000L, null)),
                answers = listOf(chosen, otherChosen, notSure),
            ),
            store.load(),
        )
        assertEquals(1, database.rows(TRIPS).size)
    }

    @Test
    fun deletingVehiclesKeepsEverythingElse() = runTest {
        saveEverything()
        val saved = checkNotNull(store.load())

        store.deleteVehicles("live")

        assertEquals(saved.copy(sightings = emptyList()), store.load())
        assertEquals(0, database.rows(TRIPS).size)
    }

    @Test
    fun aNewJourneyReplacesTheOldOneWithEverythingThatBelongsToIt() = runTest {
        saveEverything()

        store.create("next", startedAtEpochMillis = 2_000L)

        assertEquals(SavedOngoingJourney("next", startedAtEpochMillis = 2_000L), store.load())
        assertLogIsEmpty()
    }

    @Test
    fun deletingAJourneyDeletesEverythingThatBelongsToIt() = runTest {
        saveEverything()

        store.delete("another")
        assertEquals("live", store.load()?.id)
        store.delete("live")

        assertNull(store.load())
        assertLogIsEmpty()
    }

    @Test
    fun updatingADeletedJourneyDoesNothing() = runTest {
        store.create("live", startedAtEpochMillis = 1_000L)

        store.update("deleted", finishedAtEpochMillis = 9_000L, outcome = outcome)

        assertEquals(SavedOngoingJourney("live", startedAtEpochMillis = 1_000L), store.load())
    }

    @Test
    fun aFailedSaveChangesNothing() = runTest {
        saveEverything()
        val saved = store.load()
        listOf("ongoing_journeys", SIGHTINGS, "ongoing_journey_offline_periods").forEach {
            database.failInsertsInto(it)
        }

        val failures = listOf(
            runCatching { store.create("next", startedAtEpochMillis = 2_000L) },
            runCatching { store.append("live", fixes, listOf(sighting), listOf(trip.copy(id = "HSL:1004_2"))) },
            runCatching { store.replaceOfflinePeriods("live", listOf(OfflinePeriod(7_000L, null))) },
        )

        assertTrue("$failures", failures.all { it.exceptionOrNull() is SQLException })
        assertEquals(saved, store.load())
        assertEquals(1, database.rows(TRIPS).size)
    }

    /** The texts here are what earlier app versions saved, so they must stay unchanged. */
    @Test
    fun rowsKeepTheFormatOfEarlierVersions() = runTest {
        saveEverything()
        store.addAnswer("live", notSure)

        assertEquals(
            listOf(
                mapOf(
                    "journeyId" to "live",
                    "operatorId" to "40",
                    "vehicleNumber" to "446",
                    "mode" to "TRAM",
                    "routeId" to "HSL:1004",
                    "routeName" to "4",
                    "directionId" to "1",
                    "latitude" to "60.17",
                    "longitude" to "24.94",
                    "positionSource" to "GPS",
                    "atEpochMillis" to "2000",
                    "currentStopId" to "HSL:1",
                    "nextStopId" to null,
                    "tripId" to "HSL:1004_1",
                    "serviceDate" to "2026-12-27",
                ),
            ),
            database.rows(SIGHTINGS),
        )
        assertEquals(
            listOf(
                mapOf(
                    "journeyId" to "live",
                    "tripId" to "HSL:1004_1",
                    "serviceDate" to "2026-12-27",
                    "stops" to """[{"location":${locationJson("HSL:1", "STOP")},""" +
                        """"parent":${locationJson("HSL:S1", "STATION")}},""" +
                        """{"location":${locationJson("HSL:2", "STOP")}}]""",
                ),
            ),
            database.rows(TRIPS),
        )
        assertEquals(
            listOf("40/447+40/446,90/12" to "40/447+40/446", "40/447+40/446,90/12" to null),
            database.rows(ANSWERS).map { it["offeredVehiclesCsv"] to it["chosenVehicle"] },
        )
        assertEquals(
            """{"acceptedJourneyId":"live","rejected":[""" +
                """{"reason":"NOT_LEFT_AT_STOP","startedAt":1000,"endedAt":2000,"vehicle":{"operatorId":40,""" +
                """"number":446,"mode":"TRAM","routeId":"HSL:1004","routeName":"4","directionId":1,""" +
                """"tripId":"HSL:1004_1","serviceDate":"2026-12-27"}},""" +
                """{"reason":"NO_MATCHING_VEHICLE","startedAt":3000,"endedAt":4000}]}""",
            savedOutcome(),
        )
        store.update("live", finishedAtEpochMillis = 9_000L, outcome = nothingFound)
        assertEquals("{}", savedOutcome())
    }

    @Test
    fun partsThatCannotBeReadAreLeftOut() = runTest {
        saveEverything()
        store.append(
            journeyId = "live",
            fixes = emptyList(),
            sightings = listOf(sighting.copy(routeName = "unknown mode"), sighting.copy(routeName = "wrong place")),
            trips = emptyList(),
        )
        database.execute("UPDATE $SIGHTINGS SET mode = 'HOVERCRAFT' WHERE routeName = 'unknown mode'")
        database.execute("UPDATE $SIGHTINGS SET latitude = 91.0 WHERE routeName = 'wrong place'")
        database.execute("UPDATE $TRIPS SET stops = 'broken'")
        database.execute("UPDATE $ANSWERS SET offeredVehiclesCsv = 'tram'")
        database.execute("UPDATE ongoing_journeys SET outcome = 'not json'")

        val loaded = checkNotNull(store.load())

        assertEquals(nothingFound, loaded.outcome)
        assertEquals(listOf(sighting.copy(trip = null)), loaded.sightings)
        assertEquals(emptyList<VehicleAnswer>(), loaded.answers)
        assertEquals(fixes, loaded.fixes)
    }

    @Test
    fun aTripWithAnUnreadableDateIsLeftOut() = runTest {
        saveEverything()
        listOf(SIGHTINGS, TRIPS).forEach { database.execute("UPDATE $it SET serviceDate = 'today'") }

        assertEquals(listOf(sighting.copy(trip = null)), store.load()?.sightings)
    }

    @Test
    fun outcomeFieldsAddedByALaterVersionAreIgnored() = runTest {
        saveEverything()
        database.execute("""UPDATE ongoing_journeys SET outcome = '{"addedLater":1}'""")

        assertEquals(nothingFound, store.load()?.outcome)
    }

    private suspend fun saveEverything() {
        store.create("live", startedAtEpochMillis = 1_000L)
        store.append("live", fixes, listOf(sighting), listOf(trip))
        store.replaceOfflinePeriods("live", listOf(OfflinePeriod(3_000L, 4_000L)))
        store.addAnswer("live", chosen)
        store.update("live", finishedAtEpochMillis = 9_000L, outcome = outcome)
    }

    private suspend fun assertLogIsEmpty() =
        listOf("ongoing_journey_fixes", SIGHTINGS, TRIPS, "ongoing_journey_offline_periods", ANSWERS)
            .forEach { table -> assertEquals(table, 0, database.rows(table).size) }

    private suspend fun savedOutcome(): String? = database.rows("ongoing_journeys").single()["outcome"]

    private fun location(id: String, kind: TransitLocationKind) = TransitLocation(
        id = id,
        name = "Kamppi",
        position = GeoPoint(60.17, 24.94),
        kind = kind,
        modes = setOf(TransitMode.TRAM, TransitMode.BUS),
    )

    private fun locationJson(id: String, kind: String) =
        """{"id":"$id","name":"Kamppi","latitude":60.17,"longitude":24.94,"kind":"$kind","modes":["TRAM","BUS"]}"""

    private companion object {
        const val SIGHTINGS = "ongoing_journey_sightings"
        const val TRIPS = "ongoing_journey_trips"
        const val ANSWERS = "ongoing_journey_answers"
    }
}
