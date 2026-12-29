package com.proj.hslnav.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.database.internal.HslNavRoomDatabase
import com.proj.hslnav.core.database.ongoing.RoomOngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.StoredOfflinePeriod
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourney
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourneyInfo
import com.proj.hslnav.core.database.ongoing.StoredPlayerFix
import com.proj.hslnav.core.database.ongoing.StoredVehicleAnswer
import com.proj.hslnav.core.database.ongoing.StoredVehicleSighting
import com.proj.hslnav.core.database.ongoing.StoredVehicleTrip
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

    private val info = StoredOngoingJourneyInfo("live", 1_000L, null, null)
    private val fixes = listOf(
        StoredPlayerFix(60.1689, 24.9317, 8f, 1_000L, isFake = false),
        StoredPlayerFix(60.1690, 24.9320, 9f, 6_000L, isFake = true),
    )
    private val sighting = StoredVehicleSighting(
        operatorId = 40,
        vehicleNumber = 446,
        mode = "TRAM",
        routeId = "HSL:1004",
        routeName = "4",
        directionId = 1,
        latitude = 60.1689,
        longitude = 24.9317,
        positionSource = "GPS",
        atEpochMillis = 2_000L,
        currentStopId = "HSL:1",
        nextStopId = null,
        tripId = "HSL:1004_1",
        serviceDate = "2026-12-27",
    )
    private val trip = StoredVehicleTrip("HSL:1004_1", "2026-12-27", "[]")

    @After
    fun tearDown() = database.close()

    @Test
    fun everythingAppendedIsLoadedAgain() = runTest {
        val unknownTrip = sighting.copy(tripId = null, serviceDate = null, atEpochMillis = 1_500L)
        val answers = listOf(
            StoredVehicleAnswer(1_000L, listOf(listOf("40/447"), listOf("40/446")), chosenVehicles = emptyList()),
            StoredVehicleAnswer(
                rideStartedAtEpochMillis = 2_000L,
                offeredVehicles = listOf(listOf("40/447", "40/446"), listOf("40/12")),
                chosenVehicles = listOf("40/447", "40/446"),
            ),
            StoredVehicleAnswer(3_000L, listOf(listOf("40/447"), listOf("40/12")), chosenVehicles = listOf("40/12")),
        )

        store.create(info)
        store.append("live", fixes.take(1), listOf(unknownTrip), emptyList())
        store.append("live", fixes.drop(1), listOf(sighting), listOf(trip))
        store.append("live", emptyList(), emptyList(), listOf(trip))
        store.replaceOfflinePeriods("live", listOf(StoredOfflinePeriod(3_000L, null)))
        store.replaceOfflinePeriods("live", listOf(StoredOfflinePeriod(3_000L, 4_000L)))
        answers.forEach { store.addAnswer("live", it) }
        store.updateInfo(info.copy(finishedAtEpochMillis = 9_000L))

        assertEquals(
            StoredOngoingJourney(
                info = info.copy(finishedAtEpochMillis = 9_000L),
                fixes = fixes,
                sightings = listOf(unknownTrip, sighting),
                trips = listOf(trip),
                offlinePeriods = listOf(StoredOfflinePeriod(3_000L, 4_000L)),
                answers = answers,
            ),
            store.load(),
        )
    }

    @Test
    fun deletingVehiclesKeepsThePath() = runTest {
        store.create(info)
        store.append("live", fixes, listOf(sighting), listOf(trip))

        store.deleteVehicles("live")

        val loaded = checkNotNull(store.load())
        assertEquals(fixes, loaded.fixes)
        assertTrue(loaded.sightings.isEmpty() && loaded.trips.isEmpty())
    }

    @Test
    fun aNewJourneyReplacesTheOldOneAndDeletingRemovesEverything() = runTest {
        store.create(info)
        store.append("live", fixes, listOf(sighting), listOf(trip))
        store.create(info.copy(id = "next"))

        assertEquals("next", store.load()?.info?.id)
        assertTrue(store.load()?.fixes.orEmpty().isEmpty())
        assertEquals(0, rowCount("ongoing_journey_fixes"))
        assertEquals(0, rowCount("ongoing_journey_sightings"))

        store.delete("live")
        assertEquals("next", store.load()?.info?.id)
        store.delete("next")
        assertNull(store.load())
    }

    private fun rowCount(table: String): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }
}
