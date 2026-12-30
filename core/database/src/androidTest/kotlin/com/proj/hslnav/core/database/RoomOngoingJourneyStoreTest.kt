package com.proj.hslnav.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.database.internal.HslNavRoomDatabase
import com.proj.hslnav.core.database.ongoing.RoomOngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.SavedOngoingJourney
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleAnswer
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomOngoingJourneyStoreTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        HslNavRoomDatabase::class.java,
    ).build()
    private val store = RoomOngoingJourneyStore(database.ongoingJourneyDao(), database.ongoingJourneyLogDao())

    private val fixes = listOf(
        PlayerFix(GeoPoint(60.1689, 24.9317), 8f, 1_000L, isFake = false),
        PlayerFix(GeoPoint(60.1690, 24.9320), 9f, 6_000L, isFake = true),
    )
    private val stop = TransitLocation(
        id = "HSL:1",
        name = "Kamppi",
        position = GeoPoint(60.1689, 24.9317),
        kind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.TRAM),
    )
    private val trip = VehicleTrip(
        id = "HSL:1004_1",
        serviceDate = LocalDate.of(2026, 12, 27),
        stops = listOf(VehicleTripStop(stop, parentStation = null)),
    )
    private val sighting = LiveVehicle(
        id = LiveVehicleId(40, 446),
        mode = TransitMode.TRAM,
        routeId = "HSL:1004",
        routeName = "4",
        directionId = 1,
        position = GeoPoint(60.1689, 24.9317),
        positionSource = VehiclePositionSource.GPS,
        positionAtEpochMillis = 2_000L,
        currentStopId = "HSL:1",
        nextStopId = null,
        trip = trip,
    )

    @After
    fun tearDown() = database.close()

    @Test
    fun everythingAppendedIsLoadedAgain() = runTest {
        val unknownTrip = sighting.copy(trip = null, positionAtEpochMillis = 1_500L)
        val (first, coupled, other) = listOf(447, 446, 12).map { LiveVehicleId(40, it) }
        val answers = listOf(
            VehicleAnswer(1_000L, offered = listOf(listOf(first), listOf(coupled)), chosen = emptyList()),
            VehicleAnswer(
                rideStartedAtEpochMillis = 2_000L,
                offered = listOf(listOf(first, coupled), listOf(other)),
                chosen = listOf(first, coupled),
            ),
            VehicleAnswer(3_000L, offered = listOf(listOf(first), listOf(other)), chosen = listOf(other)),
        )
        val outcome = OngoingJourneyOutcome(
            acceptedJourneyId = "live",
            rejected = listOf(RejectedRide(null, RideRejectionReason.NO_MATCHING_VEHICLE, 1_000L, 2_000L)),
        )

        store.create("live", startedAtEpochMillis = 1_000L)
        store.append("live", fixes.take(1), listOf(unknownTrip), emptyList())
        store.append("live", fixes.drop(1), listOf(sighting), listOf(trip))
        store.append("live", emptyList(), emptyList(), listOf(trip))
        store.replaceOfflinePeriods("live", listOf(OfflinePeriod(3_000L, null)))
        store.replaceOfflinePeriods("live", listOf(OfflinePeriod(3_000L, 4_000L)))
        answers.forEach { store.addAnswer("live", it) }
        store.update("live", finishedAtEpochMillis = 9_000L, outcome = outcome)

        assertEquals(
            SavedOngoingJourney(
                id = "live",
                startedAtEpochMillis = 1_000L,
                finishedAtEpochMillis = 9_000L,
                outcome = outcome,
                fixes = fixes,
                sightings = listOf(unknownTrip, sighting),
                offlinePeriods = listOf(OfflinePeriod(3_000L, 4_000L)),
                answers = answers,
            ),
            store.load(),
        )
    }

    @Test
    fun deletingVehiclesKeepsThePath() = runTest {
        store.create("live", startedAtEpochMillis = 1_000L)
        store.append("live", fixes, listOf(sighting), listOf(trip))

        store.deleteVehicles("live")

        val loaded = checkNotNull(store.load())
        assertEquals(fixes, loaded.fixes)
        assertTrue(loaded.sightings.isEmpty())
        assertEquals(0, rowCount("ongoing_journey_trips"))
    }

    @Test
    fun aNewJourneyReplacesTheOldOneAndDeletingRemovesEverything() = runTest {
        store.create("live", startedAtEpochMillis = 1_000L)
        store.append("live", fixes, listOf(sighting), listOf(trip))
        store.create("next", startedAtEpochMillis = 1_000L)

        assertEquals("next", store.load()?.id)
        assertTrue(store.load()?.fixes.orEmpty().isEmpty())
        assertEquals(0, rowCount("ongoing_journey_fixes"))
        assertEquals(0, rowCount("ongoing_journey_sightings"))

        store.delete("live")
        assertEquals("next", store.load()?.id)
        store.delete("next")
        assertNull(store.load())
    }

    private fun rowCount(table: String): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }
}
