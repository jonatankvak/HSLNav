package com.helstop.core.data.ongoing

import com.helstop.core.data.rides.Spot
import com.helstop.core.data.rides.TestStop
import com.helstop.core.data.rides.TestVehicle
import com.helstop.core.data.rides.passenger
import com.helstop.core.data.rides.stopsEvery
import com.helstop.core.data.rides.toMillis
import com.helstop.core.data.rides.withPositionsOf
import com.helstop.core.model.JourneySource
import com.helstop.core.model.RejectedRide
import com.helstop.core.model.RideRejectionReason
import com.helstop.core.model.RideStatus
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehicleTripStop
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OngoingJourneyRepositoryTest {
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
    private val onTram = tram.passenger(boarding = 1, exit = 4)

    @Test
    fun finishedRideBecomesAJourney() = runTest {
        val world = world(onTram)
        world.start()

        world.goTo(tram.leaves(2) + 10)
        world.assertPhase<OngoingJourneyPhase.Tracking>()
        assertEquals(RideStatus.ONGOING, world.journey?.rides?.single()?.status)
        assertEquals("S3", world.journey?.currentVehicle?.nextStopId)
        assertEquals(PlayerLocationStatus.AVAILABLE, world.journey?.location)

        world.goTo(tram.arrivesAt(4) + 120)
        world.finish()

        val journey = world.journeys.savedJourneys.single()
        assertEquals(journey.id, world.assertPhase<OngoingJourneyPhase.Ended.Accepted>().journeyId)
        assertEquals(JourneySource.LIVE_GPS, journey.source)
        assertEquals("S1 – S4", journey.title)
        assertEquals(listOf("S1", "S2", "S3", "S4"), journey.visitedStops.map { it.stopId })
        assertTrue(journey.path.size > 30)
        val ride = journey.rides.single()
        assertEquals(TransitMode.TRAM, ride.vehicle?.mode)
        assertEquals("HSL:4", ride.vehicle?.routeId)
        assertEquals(0, ride.vehicle?.directionId)
        assertEquals("S1" to "S4", ride.boardingStopId to ride.exitStopId)
        assertTrue("vehicle positions are not kept", world.store.saved?.sightings.orEmpty().isEmpty())

        world.repository.dismiss()
        assertEquals(OngoingJourneyState.None, world.repository.state.value)
        assertNull(world.store.saved)
    }

    @Test
    fun endsByItself15MinutesAfterTheLastRide() = runTest {
        val world = world(onTram)
        world.start()

        world.goTo(tram.arrivesAt(4) + 14 * 60)
        world.assertPhase<OngoingJourneyPhase.Tracking>()

        world.goTo(tram.arrivesAt(4) + 17 * 60)
        val journey = world.journeys.savedJourneys.single()
        world.assertPhase<OngoingJourneyPhase.Ended>()
        // The quarter of an hour at the end is not part of the outing.
        assertEquals(journey.rides.single().exitedAtEpochMillis, journey.finishedAtEpochMillis)
        assertTrue(journey.path.last().recordedAtEpochMillis <= journey.finishedAtEpochMillis)
    }

    @Test
    fun changingVehiclesContinuesTheSameJourney() = runTest {
        val next = TestVehicle(
            stopsEvery(spacing = 400, count = 12).drop(4),
            startSecond = tram.arrivesAt(4) + 13 * 60,
            route = "7",
            number = 2,
        )
        val onNext = next.passenger(boarding = 0, exit = 3)
        val world = world({ if (it < tram.arrivesAt(4) + 60) onTram(it) else onNext(it) }, tram, next)
        world.start()

        world.goTo(next.arrivesAt(3) + 60)
        world.assertPhase<OngoingJourneyPhase.Tracking>()
        world.goTo(next.arrivesAt(3) + 17 * 60)

        val journey = world.journeys.savedJourneys.single()
        assertEquals(listOf("4", "7"), journey.rides.map { it.vehicle?.routeName })
        assertEquals(listOf("S1", "S2", "S3", "S4", "S5", "S6", "S7"), journey.visitedStops.map { it.stopId })
    }

    @Test
    fun aLongRideThatIsNotRecognizedDoesNotEndTheJourney() = runTest {
        // 40 minutes by a vehicle that HSL's feed does not show, and then another tram.
        val unseen = TestVehicle(
            stopsEvery(spacing = 1_500, count = 20, prefix = "U", north = 2_000.0),
            startSecond = tram.arrivesAt(4) + 120,
        )
        val next = TestVehicle(
            stopsEvery(spacing = 400, count = 12, prefix = "N", north = 2_000.0),
            startSecond = unseen.arrivesAt(16) + 300,
            route = "9",
            number = 3,
        )
        val onUnseen = unseen.passenger(boarding = 0, exit = 16)
        val onNext = next.passenger(boarding = 0, exit = 4)
        val world = world(
            {
                when {
                    it < tram.arrivesAt(4) + 60 -> onTram(it)
                    it < unseen.arrivesAt(16) + 60 -> onUnseen(it)
                    else -> onNext(it)
                }
            },
            tram,
            next,
        )
        world.start()
        world.goTo(unseen.arrivesAt(16) + 200)
        world.assertPhase<OngoingJourneyPhase.Tracking>()

        world.goTo(next.arrivesAt(4) + 120)
        world.finish()
        assertEquals(listOf("4", "9"), world.journeys.savedJourneys.single().rides.map { it.vehicle?.routeName })
        val rejected = world.assertPhase<OngoingJourneyPhase.Ended>().rejected.map { it.reason }
        assertTrue("$rejected", RideRejectionReason.NO_MATCHING_VEHICLE in rejected)
    }

    @Test
    fun finishingIsNotUndoneByLeavingTheScreen() = runTest {
        val world = world(onTram)
        world.start()
        world.goTo(tram.arrivesAt(4) + 120)

        val screen = launch(start = CoroutineStart.UNDISPATCHED) { world.repository.finish() }
        screen.cancel()
        world.goTo(tram.arrivesAt(4) + 130)

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals(1, world.journeys.savedJourneys.size)
    }

    @Test
    fun finishWorksRightAfterARestart() = runTest {
        val world = world(onTram)
        world.start()
        world.goTo(tram.arrivesAt(4) + 120)
        world.killApp()

        world.openApp(isTracking = false)
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Verifying>()
        world.runAgain()
        world.assertPhase<OngoingJourneyPhase.Ended>()
    }

    @Test
    fun anAnsweredJourneyThatCannotBeSavedIsTriedAgain() = runTest {
        val world = undecidedWorld()
        world.finish()
        world.journeys.saveFailure = IllegalStateException("disk full")
        world.repository.answer(
            checkNotNull(world.journey).questions.single().rideStartedAtEpochMillis,
            VehicleChoice.NotSure,
        )
        world.assertPhase<OngoingJourneyPhase.Verifying>()

        world.journeys.saveFailure = null
        world.runAgain()
        world.assertPhase<OngoingJourneyPhase.Ended>()
    }

    @Test
    fun closingTheAppDuringARideLosesNothing() = runTest {
        val world = world(onTram)
        world.start()
        world.goTo(tram.leaves(2) + 10)
        val pointsBefore = checkNotNull(world.journey).path.size

        world.killApp()
        world.goTo(tram.leaves(2) + 25)
        world.openApp()
        world.goTo(tram.leaves(2) + 40)
        world.assertPhase<OngoingJourneyPhase.Tracking>()
        assertTrue(checkNotNull(world.journey).path.size >= pointsBefore - 1)

        world.goTo(tram.arrivesAt(4) + 120)
        world.finish()
        val journey = world.journeys.savedJourneys.single()
        assertEquals(listOf("S1", "S2", "S3", "S4"), journey.visitedStops.map { it.stopId })
    }

    @Test
    fun theStateIsKnownAfterVerifyEvenWhileTheTrackerIsAlreadyRunning() = runTest {
        val world = world(onTram)
        world.start()
        world.killApp()
        world.openApp(isTracking = false)

        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { world.repository.run() }
        world.repository.verify()

        world.assertPhase<OngoingJourneyPhase.Tracking>()
    }

    @Test
    fun thePathOfARideIsTheSameAfterClosingTheApp() = runTest {
        val world = world(onTram)
        world.start()
        world.goTo(tram.leaves(2) + 30)
        val before = checkNotNull(world.journey).path

        world.killApp()
        world.openApp()
        world.goTo(tram.leaves(2) + 45)

        val until = (tram.leaves(2) + 20).toMillis()
        val after = checkNotNull(world.journey).path
        assertTrue(before.size > 10)
        assertEquals(
            before.filter { it.recordedAtEpochMillis <= until },
            after.filter { it.recordedAtEpochMillis <= until },
        )
    }

    @Test
    fun aRideThatEndedOfflineWaitsForTheInternet() = runTest {
        val world = world(onTram)
        world.start()
        world.goTo(tram.leaves(2) + 10)
        world.isOnline = false
        world.goTo(tram.arrivesAt(4) + 30)
        assertTrue(checkNotNull(world.journey).isOffline)

        world.finish()
        world.goTo(tram.arrivesAt(4) + 120)
        world.assertPhase<OngoingJourneyPhase.Verifying>()
        assertEquals(RideStatus.PENDING, world.journey?.rides?.single()?.status)
        assertEquals(0, world.journeys.savedJourneys.size)

        // The tram is still running, and is where its passenger's locations say it should be.
        world.isOnline = true
        world.runAgain()
        world.goTo(tram.arrivesAt(4) + 180)
        assertEquals(
            listOf("S1", "S2", "S3", "S4"),
            world.journeys.savedJourneys.single().visitedStops.map {
                it.stopId
            },
        )
    }

    @Test
    fun movingTheClockBackDoesNotMakeItWaitLongerForTheInternet() = runTest {
        val world = world(onTram)
        world.start()
        world.goTo(tram.leaves(2) + 10)
        world.isOnline = false
        world.goTo(tram.arrivesAt(4) + 30)
        world.finish()
        world.goTo(tram.arrivesAt(4) + 120)

        val run = world.runAgain()
        assertTrue(run.isActive)
        world.clockShiftMillis = -60 * 60_000L
        world.goTo(tram.arrivesAt(4) + 120 + 50)

        assertTrue(run.isCompleted)
        world.assertPhase<OngoingJourneyPhase.Verifying>()
    }

    @Test
    fun aPendingRideSurvivesARestartAndIsDroppedAfter24Hours() = runTest {
        val second = TestVehicle(
            stopsEvery(spacing = 400, count = 12).drop(4),
            startSecond = tram.arrivesAt(4) + 5 * 60,
            route = "7",
            number = 2,
        )
        val onSecond = second.passenger(boarding = 0, exit = 4)
        val world = world({ if (it < tram.arrivesAt(4) + 60) onTram(it) else onSecond(it) }, tram, second)
        world.start()
        world.goTo(second.leaves(2) + 10)
        world.isOnline = false
        val finishedAt = second.arrivesAt(4) + 30
        world.goTo(finishedAt)
        world.finish()
        world.goTo(finishedAt + 120)
        world.killApp()

        world.goTo(finishedAt + 23 * 3_600)
        world.openApp()
        world.goTo(finishedAt + 23 * 3_600 + 120)
        world.assertPhase<OngoingJourneyPhase.Verifying>()

        world.goTo(finishedAt + 24 * 3_600)
        world.runAgain()
        world.goTo(finishedAt + 24 * 3_600 + 120)
        val ended = world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals(listOf("4"), world.journeys.savedJourneys.single().rides.map { it.vehicle?.routeName })
        val dropped = ended.rejected.single()
        assertEquals(RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED, dropped.reason)
        assertEquals("7", dropped.vehicle?.routeName)
    }

    @Test
    fun withoutAVerifiedRideNoJourneyIsSavedButTheReasonIsKept() = runTest {
        val driver = TestVehicle(stopsEvery(spacing = 400, count = 12), metersPerSecond = 13.0)
        val world = world({ driver.spotAt(it).copy(north = 900.0) })
        world.start()
        world.goTo(400)
        world.finish()

        val ended = world.assertPhase<OngoingJourneyPhase.Ended.NothingVerified>()
        assertEquals(RideRejectionReason.NO_MATCHING_VEHICLE, ended.rejected.single().reason)
        assertTrue(checkNotNull(world.journey).path.isNotEmpty())
        assertEquals(0, world.journeys.savedJourneys.size)

        // The result can still be shown after a restart.
        world.killApp()
        world.openApp()
        assertEquals(ended, world.journey?.phase)
        assertTrue(checkNotNull(world.journey).path.isNotEmpty())
    }

    @Test
    fun anUnansweredQuestionIsAskedBeforeTheJourneyIsAccepted() = runTest {
        val world = undecidedWorld()
        world.finish()

        world.assertPhase<OngoingJourneyPhase.Asking>()
        assertEquals(0, world.journeys.savedJourneys.size)
        val question = checkNotNull(world.journey).questions.single()
        assertEquals(setOf("4", "10"), question.options.map { it.vehicle?.routeName }.toSet())

        world.killApp()
        world.openApp()
        world.assertPhase<OngoingJourneyPhase.Asking>()

        val chosen = question.options.first { it.vehicle?.routeName == "10" }.vehicle
        world.repository.answer(
            checkNotNull(world.journey).questions.single().rideStartedAtEpochMillis,
            choiceOf(chosen),
        )

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals("10", world.journeys.savedJourneys.single().rides.single().vehicle?.routeName)
    }

    @Test
    fun notSureKeepsOnlyTheSharedStops() = runTest {
        val world = undecidedWorld()
        val question = checkNotNull(world.journey).questions.single()
        val shared = question.options.map { option -> option.stops.map { it.stop.location.id }.toSet() }
            .reduce(Set<String>::intersect)

        world.repository.answer(question.rideStartedAtEpochMillis, VehicleChoice.NotSure)
        world.finish()

        val journey = world.journeys.savedJourneys.single()
        assertEquals(shared, journey.visitedStops.map { it.stopId }.toSet())
        assertNull(journey.rides.single().vehicle)
        assertEquals("both are trams", TransitMode.TRAM, journey.rides.single().mode)
        assertEquals(emptyList<RejectedRide>(), world.assertPhase<OngoingJourneyPhase.Ended>().rejected)
    }

    @Test
    fun notSureDuringTheRideStillShowsThatThePlayerIsOnBoard() = runTest {
        assertStillOnBoardAfterNotSure(undecidedWorld(isOnBoard = true))
    }

    @Test
    fun notSureKeepsThePlayerOnBoardUntilARideWithNothingSharedIsOver() = runTest {
        val world = undecidedWorld(sharesStops = false, isOnBoard = true)
        assertStillOnBoardAfterNotSure(world)
        assertEquals(emptyList<VehicleTripStop>(), world.journey?.passedStops())

        world.goTo(world.second + 300)
        assertEquals(emptyList<VehicleQuestion>(), world.journey?.questions)
        world.finish()

        assertNothingSharedIsTheReason(world)
    }

    private suspend fun assertStillOnBoardAfterNotSure(world: OngoingJourneyWorld) {
        world.repository.answer(
            checkNotNull(world.journey).questions.single().rideStartedAtEpochMillis,
            VehicleChoice.NotSure,
        )

        listOf("at once", "after the next match").forEach { moment ->
            val journey = checkNotNull(world.journey)
            assertEquals(moment, RideStatus.ONGOING, journey.rides.single().status)
            assertEquals(moment, emptyList<VehicleQuestion>(), journey.questions)
            val status = journey.status as OngoingJourneyStatus.Riding
            assertEquals(moment, "On your ride", status.title)
            assertEquals(moment, TransitMode.TRAM, status.mode)
            world.goTo(world.second + 6)
        }
    }

    @Test
    fun theChosenVehicleIsShownAtOnce() = runTest {
        val world = undecidedWorld(isOnBoard = true)
        val before = checkNotNull(world.journey)
        val question = before.questions.single()
        val other = checkNotNull(question.options.first { it.vehicle?.id != before.currentVehicle?.id }.vehicle)

        world.repository.answer(question.rideStartedAtEpochMillis, choiceOf(other))

        assertEquals(other.id, world.journey?.currentVehicle?.id)
    }

    /** Finish counts at such a stop too, so a warning would be wrong. */
    @Test
    fun finishingAtAStopNeedsNoWarningWhenTheVehicleDoesNotReportItsStops() = runTest {
        val tram = TestVehicle(stopsEvery(spacing = 400, count = 6), startSecond = 60, reportsStops = false)
        val world = world(tram.passenger(boarding = 0, exit = 5), tram)
        world.start()
        fun finishWarning() = (world.journey?.status as OngoingJourneyStatus.Riding).finishWarning

        world.goTo(tram.leaves(2) + 20)
        assertNotNull("between stops", finishWarning())

        world.goTo(tram.arrivesAt(3) + 15)
        assertNull("at a stop", finishWarning())
        world.finish()
        world.goTo(tram.arrivesAt(3) + 30)
        world.assertPhase<OngoingJourneyPhase.Ended.Accepted>()
    }

    @Test
    fun finishingIsOnlyWarnedAboutWhileThePlayerIsOnBoardBetweenStops() = runTest {
        val tram = TestVehicle(stopsEvery(spacing = 400, count = 6), startSecond = 60)
        val world = world(tram.passenger(boarding = 0, exit = 3), tram)
        world.start()
        fun isWarned() = (world.journey?.status as? OngoingJourneyStatus.Riding)?.finishWarning != null

        world.goTo(tram.leaves(2) + 20)
        assertTrue("between stops", isWarned())

        world.goTo(tram.arrivesAt(3) + 15)
        assertFalse("at a stop", isWarned())

        world.goTo(tram.leaves(3) + 20)
        val walkingAway = (tram.leaves(3) + 20..tram.leaves(4) + 120 step 5).map { second ->
            world.goTo(second)
            checkNotNull(world.journey)
        }
        assertFalse("just got off", walkingAway.last { it.status is OngoingJourneyStatus.Riding }.isBetweenStops)
        assertTrue("${world.journey?.status}", world.journey?.status is OngoingJourneyStatus.GotOff)
    }

    @Test
    fun anAnsweredQuestionIsGoneAtOnceAlsoWhenItHasChangedSinceThePlayerSawIt() = runTest {
        val world = undecidedWorld(isOnBoard = true)
        val seen = checkNotNull(world.journey).questions.single()
        world.goTo(world.second + 45)
        assertNotEquals(seen, checkNotNull(world.journey).questions.single())

        world.repository.answer(seen.rideStartedAtEpochMillis, VehicleChoice.NotSure)

        assertEquals(emptyList<VehicleQuestion>(), world.journey?.questions)
    }

    @Test
    fun anOfflineRideWithNothingSharedIsDroppedAfter24HoursBecauseOfItsOfflinePart() = runTest {
        val world = undecidedWorld(sharesStops = false, isOnBoard = true)
        world.repository.answer(
            checkNotNull(world.journey).questions.single().rideStartedAtEpochMillis,
            VehicleChoice.NotSure,
        )
        world.isOnline = false
        val finishedAt = world.second + 90
        world.goTo(finishedAt)
        world.finish()
        world.goTo(finishedAt + 120)
        world.assertPhase<OngoingJourneyPhase.Verifying>()
        assertEquals(RideStatus.PENDING, world.journey?.rides?.single()?.status)

        world.goTo(finishedAt + 24 * 3_600)
        world.runAgain()
        world.goTo(finishedAt + 24 * 3_600 + 120)
        val reasons = world.assertPhase<OngoingJourneyPhase.Ended>().rejected.map { it.reason }
        assertEquals(listOf(RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED), reasons)
        assertEquals(0, world.journeys.savedJourneys.size)
    }

    @Test
    fun notSureAfterBeingAskedAgainKeepsStopsThatOnlyTheTurnedDownVehicleDidNotServe() = runTest {
        val stops = stopsEvery(spacing = 400, count = 7)
        fun tram(number: Int, sharedStops: Int) = TestVehicle(
            stops = stops.mapIndexed { index, stop -> if (index < sharedStops) stop else stop.copy("$number-$index") },
            startSecond = 61,
            route = "$number",
            number = number,
        )
        val turnsOff = TestVehicle(stops.take(3) + TestStop("away", Spot(east = 800.0, north = 400.0)), route = "1")
        val real = tram(number = 2, sharedStops = 7)
        val player = TestVehicle(stops).passenger(boarding = 0, exit = 5)
        val world = world(player, turnsOff, real, tram(number = 3, sharedStops = 5), tram(number = 4, sharedStops = 1))
        world.start()

        val asked = mutableListOf<List<String?>>()
        (5..real.leaves(5) + 120 step 5).forEach { second ->
            world.goTo(second)
            checkNotNull(world.journey).questions.forEach { question ->
                val answer = if (asked.isEmpty()) question.choiceOf(question.options.first()) else VehicleChoice.NotSure
                asked += question.options.map { it.vehicle?.routeName }
                world.repository.answer(question.rideStartedAtEpochMillis, answer)
            }
        }
        world.finish()

        assertEquals(listOf(listOf("1", "4"), listOf("2", "3")), asked)
        val saved = world.journeys.savedJourneys.single()
        assertEquals(listOf("S0", "S1", "S2", "S3", "S4"), saved.visitedStops.map { it.stopId })
    }

    @Test
    fun trainsWithTheSameStationsAreNeverAskedAboutWhenOneIsSlightlyBehind() = runTest {
        fun train(platform: Int, startSecond: Int, route: String) = TestVehicle(
            stops = stopsEvery(spacing = 1_000, count = 6).map { it.copy(id = "${it.id}-$platform", station = it.id) },
            startSecond = startSecond,
            metersPerSecond = 15.0,
            mode = TransitMode.COMMUTER_RAIL,
            route = route,
            number = platform,
        )
        val ahead = train(platform = 1, startSecond = 60, route = "K")
        val behind = train(platform = 2, startSecond = 66, route = "I")
        val world = world(ahead.passenger(boarding = 0, exit = 4), ahead, behind)
        world.start()

        val mostVehicles = (5..ahead.leaves(4) + 120 step 5).maxOf { second ->
            world.goTo(second)
            val journey = checkNotNull(world.journey)
            assertEquals("asked at $second s", emptyList<VehicleQuestion>(), journey.questions)
            journey.rides.maxOfOrNull { it.options.size } ?: 0
        }
        world.finish()

        assertEquals("both trains were possible", 2, mostVehicles)
        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals("K", world.journeys.savedJourneys.single().rides.single().vehicle?.routeName)
    }

    @Test
    fun notSureTellsWhyARideWithNothingSharedDoesNotCount() = runTest {
        val world = undecidedWorld(sharesStops = false)
        world.finish()
        world.repository.answer(
            checkNotNull(world.journey).questions.single().rideStartedAtEpochMillis,
            VehicleChoice.NotSure,
        )

        assertNothingSharedIsTheReason(world)
        world.killApp()
        world.openApp()
        assertNothingSharedIsTheReason(world)
    }

    @Test
    fun aQuestionThatIsNeverAnsweredCountsAsNotSure() = runTest {
        val world = undecidedWorld(sharesStops = false)
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Asking>()

        world.killApp()
        world.goTo(2 * 24 * 3_600)
        world.openApp()
        world.runAgain()

        assertNothingSharedIsTheReason(world)
    }

    private fun assertNothingSharedIsTheReason(world: OngoingJourneyWorld) {
        val ended = world.assertPhase<OngoingJourneyPhase.Ended.NothingVerified>()
        assertEquals(listOf(RideRejectionReason.NOTHING_SHARED), ended.rejected.map { it.reason })
        assertEquals(0, world.journeys.savedJourneys.size)
    }

    @Test
    fun aJourneyThatCannotBeSavedIsTriedAgain() = runTest {
        val world = world(onTram)
        world.start()
        world.goTo(tram.arrivesAt(4) + 120)
        val diskFull = IllegalStateException("disk full")
        world.journeys.saveFailure = diskFull
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Verifying>()
        assertTrue("the failure is reported", diskFull in world.diagnostics.failures)

        world.journeys.saveFailure = null
        world.runAgain()
        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals(1, world.journeys.savedJourneys.size)
    }

    @Test
    fun aFullPhoneDoesNotStopTracking() = runTest {
        val world = world(onTram)
        world.start()
        world.goTo(tram.leaves(2) + 10)
        world.store.isFull = true
        world.goTo(tram.leaves(2) + 40)
        world.store.isFull = false
        world.goTo(tram.arrivesAt(4) + 120)

        val stored = checkNotNull(world.store.saved)
        val pauses = stored.fixes.zipWithNext { from, to -> to.atEpochMillis - from.atEpochMillis }
        assertEquals("nothing was skipped", 1, pauses.distinct().size)
        world.finish()
        assertEquals(1, world.journeys.savedJourneys.size)
    }

    @Test
    fun aFullPhoneCannotStartAJourney() = runTest {
        val world = world(onTram)
        world.store.isFull = true

        assertTrue(world.repository.start().exceptionOrNull() is PhoneFullException)
        assertNull(world.journey)

        world.store.isFull = false
        world.start()
        world.assertPhase<OngoingJourneyPhase.Tracking>()
    }

    @Test
    fun startingTwiceKeepsTheFirstJourney() = runTest {
        val world = world(onTram)
        world.start()
        val id = checkNotNull(world.journey).id
        world.goTo(30)

        world.start()

        assertEquals(id, world.journey?.id)
        assertNotNull(world.store.saved)
    }

    @Test
    fun verifyRecoversOfflineAskingAfterRestart() = runTest {
        val world = undecidedWorld()
        world.finish()
        world.assertPhase<OngoingJourneyPhase.Asking>()

        // Restart offline: the saved journey reloads as Verifying and verify() must recover Asking without internet.
        world.killApp()
        world.isOnline = false
        world.openApp(isTracking = false)
        world.verifyAgain()
        world.assertPhase<OngoingJourneyPhase.Asking>()
    }

    @Test
    fun lookAgainFlushesNewlyFetchedTripsEvenWhenNeverOffline() = runTest {
        var knowsTrip = false
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { second ->
                tram.sightings(second..second).map { sighting ->
                    if (knowsTrip) sighting else sighting.copy(trip = null)
                }
            },
            player = onTram,
        )
        world.start()
        world.goTo(tram.arrivesAt(4) + 60)
        // Trip becomes available right as verification runs while online the whole time.
        knowsTrip = true
        world.journeys.saveFailure = IllegalStateException("disk full")
        world.finish()
        world.goTo(tram.arrivesAt(4) + 120)

        world.assertPhase<OngoingJourneyPhase.Verifying>()
        assertTrue(
            "newly fetched trip must be flushed to Room even when never offline",
            world.store.savedTrips.isNotEmpty(),
        )

        // Even after a restart when the trip is no longer served live, the flushed trip verifies the ride.
        world.killApp()
        knowsTrip = false
        world.journeys.saveFailure = null
        world.openApp(isTracking = false)
        world.verifyAgain()

        world.assertPhase<OngoingJourneyPhase.Ended>()
        assertEquals(1, world.journeys.savedJourneys.size)
    }

    /** Both trams report the same places, but one of them skips stops. */
    private suspend fun TestScope.undecidedWorld(
        sharesStops: Boolean = true,
        isOnBoard: Boolean = false,
    ): OngoingJourneyWorld {
        val local = TestVehicle(stopsEvery(spacing = 400, count = 6), route = "4")
        val express = TestVehicle(
            stops = listOf(local.stops[0], TestStop("X2", local.stops[2].spot), local.stops[4])
                .map { if (sharesStops) it else it.copy(id = "other-${it.id}") },
            metersPerSecond = 800.0 / (local.arrivesAt(2) - local.leaves(0)),
            route = "10",
            number = 2,
        )
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { local.sightings(it..it) + express.withPositionsOf(local, it..it) },
            player = local.passenger(boarding = 0, exit = 4),
        )
        world.start()
        world.goTo(if (isOnBoard) local.leaves(3) + 10 else local.leaves(4) + 120)
        return world
    }

    private fun TestScope.world(player: (Int) -> Spot?, vararg vehicles: TestVehicle = arrayOf(tram)) =
        OngoingJourneyWorld(this, { second -> vehicles.flatMap { it.sightings(second..second) } }, player)
}
