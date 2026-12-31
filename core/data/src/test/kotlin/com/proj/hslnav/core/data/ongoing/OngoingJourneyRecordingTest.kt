package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.offline
import com.proj.hslnav.core.data.rides.passenger
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.toMillis
import com.proj.hslnav.core.database.ongoing.SavedOngoingJourney
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.OfflinePeriod
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is recorded of an **Ongoing Journey**, and that its saved copy is complete. */
class OngoingJourneyRecordingTest {
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
    private val onTram = tram.passenger(boarding = 1, exit = 11)

    /** A moment on board, between two stops. */
    private val onBoard = tram.leaves(2) + 10

    @Test
    fun aLocationFromBeforeTheStartIsIgnored() = runTest {
        val world = OngoingJourneyWorld(this, { emptyList() }, { if (it <= 40) Spot(0.0) else null })
        world.goTo(100)
        world.start()
        world.goTo(130)

        assertEquals(PlayerLocationStatus.AVAILABLE, world.journey?.location)
        assertTrue(world.saved.fixes.isEmpty())
    }

    @Test
    fun aRepeatedLocationIsIgnoredAlsoAfterARestart() = runTest {
        val world = OngoingJourneyWorld(this, { emptyList() }, { if (it <= 40) Spot(0.0) else null })
        world.start()
        world.goTo(60)
        val before = world.saved.fixes
        world.killApp()
        world.openApp()
        world.goTo(90)

        assertEquals(40.toMillis(), before.last().atEpochMillis)
        assertEquals(before, world.saved.fixes)
    }

    @Test
    fun aPositionEveryFewSecondsIsEnoughButStopsAreNeverSkipped() = runTest {
        val world = world()
        world.start()
        world.goTo(tram.arrivesAt(3) + 5)

        val ridden = (tram.leaves(1)..tram.arrivesAt(2)).map { it.toMillis() }
        val kept = world.saved.sightings.filter { it.positionAtEpochMillis in ridden }
        assertTrue("${kept.size} of ${ridden.size}", kept.size in ridden.size / 3..ridden.size / 3 + 4)
        val arrival = world.saved.sightings.first { it.currentStopId == "S2" }
        assertEquals(tram.arrivesAt(2).toMillis(), arrival.positionAtEpochMillis)
    }

    @Test
    fun aVehicleFromTheFutureIsIgnored() = runTest {
        val wrongClock = TestVehicle(tram.stops, number = 2)
        val world = world { tram.sightings(it..it) + wrongClock.sightings(it + 600..it + 600) }
        world.start()
        world.goTo(onBoard)

        assertEquals(setOf(tram.id), world.saved.sightings.map { it.id }.toSet())
    }

    @Test
    fun aVehicleThatWasOnlyNearbyIsNotMatchedAnyMoreAfterHalfAnHour() = runTest {
        val later = TestVehicle(tram.stops, startSecond = 40 * 60, number = 2)
        val onLater = later.passenger(boarding = 1, exit = 4)
        val passing = TestVehicle(stopsEvery(spacing = 400, count = 12, prefix = "P", north = 300.0), number = 3)
        val matched = mutableListOf<Pair<Int, Int>>()
        lateinit var world: OngoingJourneyWorld
        world = OngoingJourneyWorld(
            test = this,
            sightings = { later.sightings(it..it) + if (it <= 100) passing.sightings(it..it) else emptyList() },
            player = onLater,
            onDiagnosticEvent = { event ->
                if (event is DiagnosticEvent.RidesMatched) {
                    matched += event.vehiclePositionCount to world.saved.sightings.count { it.id == later.id }
                }
            },
        )
        world.start()
        world.goTo(later.leaves(2) + 10)

        val (used, savedOfLater) = matched.last()
        assertEquals("only the one the player is on", savedOfLater, used)
        assertTrue("the saved copy keeps both", world.saved.sightings.any { it.id == passing.id })
    }

    @Test
    fun aRestartKeepsWhatWasSavedAndSavesNothingTwice() = runTest {
        val world = world()
        world.start()
        world.goTo(onBoard)
        world.isOnline = false
        world.goTo(onBoard + 20)
        world.isOnline = true
        world.goTo(onBoard + 40)
        val before = world.saved

        world.killApp()
        world.openApp()
        world.goTo(onBoard + 46)

        assertEquals(1, before.offlinePeriods.size)
        assertEquals(before.fixes, world.saved.fixes.take(before.fixes.size))
        assertEquals(before.offlinePeriods, world.saved.offlinePeriods)
        assertTrue(world.saved.sightings.size > before.sightings.size)
        assertEquals("the trip was already saved", 1, world.store.savedTrips.size)
    }

    @Test
    fun whatCouldNotBeSavedOnAFullPhoneIsSavedLater() = runTest {
        val other = TestVehicle(tram.stops.map { it.copy(id = "other-${it.id}") }, route = "10", number = 2)
        val world = world { tram.sightings(it..it) + other.sightings(it..it) }
        world.start()
        world.goTo(onBoard)
        world.store.isFull = true
        val question = checkNotNull(world.journey).questions.single()
        world.repository.answer(question.rideStartedAtEpochMillis, question.choiceOf(question.options.first()))
        assertTrue(world.saved.answers.isEmpty())

        world.store.isFull = false
        world.goTo(onBoard + 10)
        assertEquals(1, world.saved.answers.size)

        world.killApp()
        world.openApp()
        world.goTo(onBoard + 20)
        assertEquals(1, world.saved.answers.size)
        assertEquals(emptyList<VehicleQuestion>(), world.journey?.questions)
    }

    @Test
    fun anEndThatCouldNotBeSavedOnAFullPhoneIsSavedLater() = runTest {
        val world = world()
        world.start()
        world.goTo(30)
        world.store.isFull = true
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertNull(world.saved.finishedAtEpochMillis)

        world.store.isFull = false
        world.verifyAgain()
        world.killApp()
        world.openApp(isTracking = false)
        world.verifyAgain()

        assertEquals(30.toMillis(), world.saved.finishedAtEpochMillis)
        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertTrue("vehicles are not needed any more", world.saved.sightings.isEmpty())
    }

    @Test
    fun aFinishThatCouldNotBeSavedOnAFullPhoneIsSavedLater() = runTest {
        val world = world()
        world.start()
        world.goTo(tram.leaves(4))
        world.store.isFull = true
        world.journeys.saveFailure = IllegalStateException("disk full")
        world.finish()
        val finishedAt = world.assertPhase<OngoingJourneyPhase.Verifying>().finishedAtEpochMillis
        assertNull(world.saved.finishedAtEpochMillis)

        world.store.isFull = false
        world.verifyAgain()

        assertEquals(tram.leaves(4).toMillis(), finishedAt)
        assertEquals(finishedAt, world.saved.finishedAtEpochMillis)
    }

    @Test
    fun aDismissedJourneyThatCouldNotBeDeletedIsDeletedLater() = runTest {
        val world = world()
        world.start()
        world.goTo(30)
        world.finish()
        world.store.isFull = true
        world.repository.dismiss()
        assertEquals(OngoingJourneyState.None, world.repository.state.value)
        assertEquals(30.toMillis(), world.saved.finishedAtEpochMillis)

        world.store.isFull = false
        world.verifyAgain()

        assertNull(world.store.saved)
    }

    @Test
    fun aLocationAfterTheEndIsIgnored() = runTest {
        lateinit var world: OngoingJourneyWorld
        world = OngoingJourneyWorld(
            test = this,
            sightings = { tram.sightings(it..it) },
            player = onTram,
            onDiagnosticEvent = { if (it is DiagnosticEvent.JourneyFinished) world.reportLocation(Spot(0.0)) },
        )
        world.start()
        world.goTo(32)
        world.finish()
        world.goTo(60)

        assertEquals(30.toMillis(), world.saved.fixes.last().atEpochMillis)
    }

    @Test
    fun connectingAtTheStartIsNotOffline() = runTest {
        val world = world()
        world.isOnline = false
        world.start()
        world.goTo(4)
        world.isOnline = true
        world.goTo(60)

        assertEquals(emptyList<OfflinePeriod>(), world.saved.offlinePeriods)
        assertEquals(false, world.journey?.isOffline)
    }

    @Test
    fun aLostConnectionCountsFromTheLastVehicleSeen() = runTest {
        val world = world { if (it <= 100) tram.sightings(it..it) else emptyList() }
        world.start()
        world.goTo(139)
        world.isOnline = false
        world.goTo(160)

        assertEquals(listOf(world.lastSeenMillis() to null), world.offlineTimes())
        assertEquals(true, world.journey?.isOffline)
        world.goTo(200)
        assertEquals("only one", 1, world.saved.offlinePeriods.size)
    }

    @Test
    fun aQuietStreetDoesNotMakeTheOfflineTimeLonger() = runTest {
        val world = world { if (it <= 100) tram.sightings(it..it) else emptyList() }
        world.start()
        world.goTo(999)
        world.isOnline = false
        world.goTo(1_020)

        assertEquals(listOf(offline(from = 940, to = null)), world.saved.offlinePeriods)
    }

    @Test
    fun beingOnlineAgainWaitsForTheFollowedVehicle() = runTest {
        val backAt = onBoard + 60
        val world = world { if (it in onBoard..backAt + 7) emptyList() else tram.sightings(it..it) }
        world.loseConnection(from = onBoard, to = backAt)

        world.goTo(backAt + 7)
        assertNull("still looking", world.saved.offlinePeriods.single().endedAtEpochMillis)
        assertEquals("but not offline", false, world.journey?.isOffline)
        world.goTo(backAt + 14)
        assertEquals((backAt + 1).toMillis(), world.saved.offlinePeriods.single().endedAtEpochMillis)
    }

    @Test
    fun aFollowedVehicleThatIsGoneIsNotWaitedForLong() = runTest {
        val backAt = onBoard + 60
        val world = world { if (it >= onBoard) emptyList() else tram.sightings(it..it) }
        world.loseConnection(from = onBoard, to = backAt)

        world.goTo(backAt + 19)
        assertNull(world.saved.offlinePeriods.single().endedAtEpochMillis)
        world.goTo(backAt + 27)
        assertEquals((backAt + 1).toMillis(), world.saved.offlinePeriods.single().endedAtEpochMillis)
    }

    @Test
    fun losingTheConnectionAgainWhileLookingKeepsOnePeriod() = runTest {
        val backAt = onBoard + 60
        val world = world { if (it >= onBoard) emptyList() else tram.sightings(it..it) }
        world.loseConnection(from = onBoard, to = backAt)
        world.goTo(backAt + 10)
        world.isOnline = false
        world.goTo(backAt + 60)
        assertNull(world.saved.offlinePeriods.single().endedAtEpochMillis)
        world.isOnline = true
        world.goTo(backAt + 90)

        assertEquals(
            listOf(world.lastSeenMillis() to (backAt + 61).toMillis()),
            world.offlineTimes(),
        )
    }

    @Test
    fun theTimeTheAppWasClosedCountsAsOffline() = runTest {
        val world = world()
        world.start()
        world.goTo(onBoard)
        world.killApp()
        val closedAt = maxOf(world.lastSeenMillis(), world.saved.fixes.last().atEpochMillis)
        world.goTo(onBoard + 120)
        world.openApp()
        world.goTo(onBoard + 140)

        assertEquals(listOf(closedAt to (onBoard + 120).toMillis()), world.offlineTimes())
    }

    @Test
    fun theTimeWithoutAHostCountsAsOffline() = runTest {
        val world = world()
        world.repository.start().getOrThrow()
        val run = world.runAgain()
        world.goTo(onBoard)
        run.cancelAndJoin()
        val stoppedAt = maxOf(world.lastSeenMillis(), world.saved.fixes.last().atEpochMillis)
        world.goTo(onBoard + 120)
        world.runAgain()
        world.goTo(onBoard + 140)

        assertEquals(listOf(stoppedAt to (onBoard + 120).toMillis()), world.offlineTimes())
    }

    @Test
    fun aTripThatBecomesKnownRightAfterTheEndIsWaitedFor() = runTest {
        var knowsTrip = false
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { second ->
                tram.sightings(second..second).map { if (knowsTrip) it else it.copy(trip = null) }
            },
            player = tram.passenger(boarding = 1, exit = 4),
        )
        world.start()
        world.goTo(tram.arrivesAt(4) + 60)
        world.finish()
        world.goTo(world.second + 5)
        world.assertPhase<OngoingJourneyPhase.Verifying>()

        knowsTrip = true
        world.goTo(world.second + 5)

        world.assertPhase<OngoingJourneyPhase.Ended>()
    }

    @Test
    fun waitingForTheInternetAfterTheEndIsNotOfflineTime() = runTest {
        var knowsTrip = false
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { second ->
                tram.sightings(second..second).map { if (knowsTrip) it else it.copy(trip = null) }
            },
            player = tram.passenger(boarding = 1, exit = 4),
        )
        world.start()
        world.goTo(tram.arrivesAt(4) + 60)
        world.journeys.saveFailure = IllegalStateException("disk full")
        world.repository.finish()
        world.killApp()
        knowsTrip = true
        world.isOnline = false
        world.openApp(isTracking = false)
        world.verifyAgain()
        world.goTo(world.second + 30)
        world.isOnline = true
        world.goTo(world.second + 30)

        assertTrue("it looked again", world.store.savedTrips.isNotEmpty())
        world.assertPhase<OngoingJourneyPhase.Verifying>()
        assertEquals(emptyList<OfflinePeriod>(), world.saved.offlinePeriods)
    }

    private suspend fun OngoingJourneyWorld.loseConnection(from: Int, to: Int) {
        start()
        goTo(from)
        isOnline = false
        goTo(to)
        isOnline = true
    }

    private val OngoingJourneyWorld.saved: SavedOngoingJourney get() = checkNotNull(store.saved)

    private fun OngoingJourneyWorld.lastSeenMillis(): Long = saved.sightings.maxOf { it.positionAtEpochMillis }

    private fun OngoingJourneyWorld.offlineTimes() =
        saved.offlinePeriods.map { it.startedAtEpochMillis to it.endedAtEpochMillis }

    private fun TestScope.world(sightings: (Int) -> List<LiveVehicle> = { tram.sightings(it..it) }) =
        OngoingJourneyWorld(this, sightings, onTram)
}
