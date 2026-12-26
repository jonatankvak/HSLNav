package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.PlayerFix
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.offline
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.toMillis
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourneyInfo
import com.proj.hslnav.core.database.ongoing.StoredVehicleSighting
import com.proj.hslnav.core.database.ongoing.StoredVehicleTrip
import com.proj.hslnav.core.model.LiveVehicleId
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OngoingJourneyLogTest {
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
    private val log = OngoingJourneyLog("live", 100.toMillis())

    @Test
    fun oldAndRepeatedFixesAreIgnored() {
        assertFalse("before the start", log.addFix(fix(40)))
        assertTrue(log.addFix(fix(101)))
        assertFalse(log.addFix(fix(101)))
        assertTrue(log.addFix(fix(106)))
        log.finish(107.toMillis())
        assertFalse("after the end", log.addFix(fix(111)))
        assertEquals(2, log.fixes.size)
    }

    @Test
    fun aPositionEveryFewSecondsIsEnoughButStopsAreNeverSkipped() {
        val seconds = tram.leaves(1) - 1..tram.arrivesAt(2) + 1
        val kept = seconds.flatMap { log.addSightings(tram.sightings(it..it), it.toMillis()) }

        assertTrue("${kept.size} of ${seconds.count()}", kept.size in seconds.count() / 3..seconds.count() / 3 + 4)
        val arrival = kept.first { it.currentStopId == "S2" }
        assertEquals(tram.arrivesAt(2).toMillis(), arrival.positionAtEpochMillis)
    }

    @Test
    fun vehiclesFromTheFutureAreIgnored() {
        assertEquals(0, log.addSightings(tram.sightings(900..900), 100.toMillis()).size)
    }

    @Test
    fun vehiclesThatWereOnlyNearbyAreForgottenAfterHalfAnHour() {
        val other = TestVehicle(tram.stops, number = 2)
        log.addSightings(tram.sightings(100..100) + other.sightings(100..100), 100.toMillis())

        log.forgetVehicles(needed = setOf(tram.id), nowMillis = (100 + 30 * 60).toMillis())
        assertEquals(2, log.toRideLog(0).vehicleSightings.size)
        log.forgetVehicles(needed = setOf(tram.id), nowMillis = (101 + 30 * 60).toMillis())
        assertEquals(listOf(tram.id), log.toRideLog(0).vehicleSightings.map { it.id })
    }

    @Test
    fun theSavedLogIsTheSameAfterARestart() = runTest {
        val store = InMemoryOngoingJourneyStore()
        val saver = OngoingJourneySaver(store, StandardTestDispatcher(testScheduler))
        val answer = VehicleAnswer(100.toMillis(), setOf(tram.id, LiveVehicleId(90, 7)), tram.id)
        saver.create(log)
        listOf(101, 106).map(::fix).forEach {
            log.addFix(it)
            saver.add(it)
        }
        saver.add(log.addSightings(tram.sightings(101..101).map { it.copy(trip = null) }, 101.toMillis()))
        saver.flush(log.id)
        saver.add(log.addSightings(tram.sightings(110..110), 110.toMillis()))
        saver.flush(log.id)
        log.offlinePeriods = listOf(offline(120, null))
        saver.saveOfflinePeriods(log)
        log.answers = listOf(answer)
        saver.saveAnswer(log.id, answer)

        val loaded = checkNotNull(OngoingJourneySaver(store, StandardTestDispatcher(testScheduler)).load())

        assertEquals(log.toRideLog(0), loaded.log.toRideLog(0))
        assertEquals(listOf(answer), loaded.log.answers)
        assertEquals(null, loaded.outcome)
    }

    @Test
    fun unreadablePartsOfTheSavedLogAreSkipped() = runTest {
        val store = InMemoryOngoingJourneyStore()
        val info = StoredOngoingJourneyInfo("live", 100.toMillis(), null, outcome = "not json")
        val sighting = StoredVehicleSighting(
            40, 1, "TRAM", "HSL:4", "4", 0, 60.17, 24.94, "GPS", 101.toMillis(), null, null, "trip", "2026-12-27",
        )
        store.create(info)
        store.append(
            journeyId = "live",
            fixes = emptyList(),
            sightings = listOf(sighting, sighting.copy(mode = "HOVERCRAFT")),
            trips = listOf(StoredVehicleTrip("trip", "2026-12-27", "broken")),
        )

        val loaded = checkNotNull(OngoingJourneySaver(store, StandardTestDispatcher(testScheduler)).load())

        assertEquals(OngoingJourneyOutcome(null, emptyList()), loaded.outcome)
        assertEquals(listOf(null), loaded.log.toRideLog(0).vehicleSightings.map { it.trip })
    }

    private fun fix(second: Int) = PlayerFix(Spot(second.toDouble()).toGeoPoint(), 10f, second.toMillis())
}
