package com.helstop.core.data.ongoing

import com.helstop.core.model.GeoPoint
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.LiveVehicle
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.RejectedRide
import com.helstop.core.model.Ride
import com.helstop.core.model.RideRejectionReason
import com.helstop.core.model.RideStatus
import com.helstop.core.model.RideStop
import com.helstop.core.model.RideVehicle
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehiclePositionSource
import com.helstop.core.model.VehicleTrip
import com.helstop.core.model.VehicleTripStop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OngoingJourneyStatusTest {
    private val stopA = tripStop("HSL:1", "Lasipalatsi")
    private val stopB = tripStop("HSL:2", "Kauppatori")
    private val stopC = tripStop("HSL:3", "Katajanokka")
    private val tram4 = ride("4", stopA, stopB)
    private val tram10 = ride("10", stopA, stopC)

    @Test
    fun lookingSaysWhatToDo() {
        assertCopy("Looking for your ride", "Board any HSL vehicle", tracking())
        assertCopy("Recording offline", "No internet", tracking().copy(isOffline = true))
    }

    @Test
    fun ridingIsAboutTheNextStop() {
        val journey = onBoard(nextStop = stopB)

        assertCopy("Kauppatori", "Tram 4 · next stop", journey)
        assertCopy("Recording offline", "Tram 4 · no internet", journey.copy(isOffline = true))
        assertCopy("Katajanokka", "Tram 4 · last stop", onBoard(currentStop = stopC))
        assertCopy("On your ride", "Tram 4", onBoard())
    }

    @Test
    fun theStopThatIsStillTheNextOneHasNotBeenPassed() {
        assertEquals("on the way", 2, riding(onBoard(nextStop = stopC)).passedStopCount)
        assertEquals("standing there", 1, riding(onBoard(nextStop = stopB, currentStop = stopB)).passedStopCount)
        assertEquals("at the last stop", 2, riding(onBoard(currentStop = stopB)).passedStopCount)
    }

    @Test
    fun aVehicleThatIsNotSeenRightNowIsStillNamed() {
        val journey = tracking(MatchedRide(RideStatus.ONGOING, listOf(tram4)))

        assertCopy("On your ride", "Tram 4", journey)
        assertEquals(VehicleRoute(TransitMode.TRAM, "4"), riding(journey).route)
    }

    @Test
    fun onlyFinishingBetweenStopsNeedsAWarning() {
        val betweenStops = onBoard(nextStop = stopB)

        assertEquals("Still on tram 4?", riding(betweenStops).finishWarning?.title)
        listOf(
            "at a stop" to onBoard(nextStop = stopB, currentStop = stopA),
            "just got off" to betweenStops.copy(hasLeftVehicle = true),
            "offline, where the vehicle is now is not known" to betweenStops.copy(isOffline = true),
            "no vehicle" to tracking(notSure(RideStatus.ONGOING, tram4, tram10)),
        ).forEach { (reason, journey) -> assertNull(reason, riding(journey).finishWarning) }
    }

    @Test
    fun afterNotSureOnlyTheSharedStopsAndModeAreKnown() {
        val journey = tracking(notSure(RideStatus.ONGOING, tram4, tram10))

        assertCopy("On your ride", "Tram · shared stops count", journey)
        assertCopy("Recording offline", "Tram · no internet", journey.copy(isOffline = true))
        assertEquals(TransitMode.TRAM, riding(journey).mode)
        assertNull(riding(journey).route)
        assertEquals(1, riding(journey).passedStopCount)

        val bus = ride("20", stopA, stopC, mode = TransitMode.BUS)
        val tramOrBus = tracking(notSure(RideStatus.ONGOING, tram4, bus))
        assertCopy("On your ride", "Shared stops count", tramOrBus)
        assertNull(riding(tramOrBus).mode)
    }

    @Test
    fun afterGettingOffItSaysThatTheLastRideCounts() {
        val rides = listOf(MatchedRide(RideStatus.VERIFIED, listOf(ride("7", stopB, stopC, stopA))))
        val hint = "Or board again. Ends by itself after ~15 min."

        assertCopy("Tram 7 counts · 3 stops", hint, tracking().copy(rides = rides))
        assertCopy(
            "Tram 4 counts · 2 stops",
            hint,
            tracking().copy(rides = rides + MatchedRide(RideStatus.VERIFIED, listOf(tram4))),
        )
        assertCopy("Your ride counts · 1 stop", hint, tracking(notSure(RideStatus.VERIFIED, tram4, tram10)))
    }

    @Test
    fun aPendingRideStaysOfflineAndNeverCountsYet() {
        val journey = tracking(MatchedRide(RideStatus.PENDING, listOf(tram4)))

        assertCopy("Recording offline", "Tram 4 · no internet", journey.copy(isOffline = true))
        assertCopy("Looking for your ride", "Board any HSL vehicle", journey)
    }

    @Test
    fun aLocationProblemComesBeforeTheRide() {
        val journey = onBoard(nextStop = stopB)
        val text = "We can't see your ride without it."

        mapOf(
            PlayerLocationStatus.TURNED_OFF to "Location is off",
            PlayerLocationStatus.PERMISSION_REQUIRED to "Location is off",
            PlayerLocationStatus.APPROXIMATE_ONLY to "Precise location is off",
        ).forEach { (location, title) -> assertCopy(title, text, journey.copy(location = location)) }
        assertCopy("Kauppatori", "Tram 4 · next stop", journey.copy(location = PlayerLocationStatus.LOCATING))
    }

    @Test
    fun anOpenQuestionComesBeforeEverythingElse() {
        val question = VehicleQuestion(MatchedRide(RideStatus.ONGOING, listOf(tram4, tram10)))
        val riding = onBoard(nextStop = stopB).copy(
            phase = OngoingJourneyPhase.Tracking(listOf(question)),
            location = PlayerLocationStatus.TURNED_OFF,
        )

        assertEquals("Which tram are you on?", riding.status.title)
        assertEquals("Your answer decides which stops count.", (riding.status as OngoingJourneyStatus.Asking).text)
        assertEquals("the question has its own notification", "Location is off", riding.statusCopy().title)
    }

    @Test
    fun aFinishedJourneyWaitsForTheAnswer() {
        val question = VehicleQuestion(MatchedRide(RideStatus.VERIFIED, listOf(tram4, tram10)))
        val verifying = OngoingJourneyPhase.Verifying(60_000L, listOf(question))

        assertEquals("Which tram were you on?", tracking().copy(phase = verifying).status.title)
        assertCopy(
            "Which tram were you on?",
            "Answer to see your rewards.",
            tracking().copy(phase = verifying.asking(listOf(question))),
        )
    }

    @Test
    fun theQuestionOnlyNamesAModeThatAllVehiclesShare() {
        fun title(vararg rides: Ride) = VehicleQuestion(MatchedRide(RideStatus.ONGOING, rides.toList())).title

        assertEquals("Which one are you on?", title(tram4, ride("20", stopA, stopC, mode = TransitMode.BUS)))
        assertEquals(
            "no single word for one",
            "Which one are you on?",
            title(
                ride("U", stopA, stopB, mode = TransitMode.COMMUTER_RAIL),
                ride("X", stopA, stopC, mode = TransitMode.COMMUTER_RAIL),
            ),
        )
    }

    @Test
    fun checkingNeedsTheInternetForOfflineParts() {
        val verifying = tracking().copy(phase = OngoingJourneyPhase.Verifying(60_000L))

        assertCopy("Checking your rides", "You can close the app. We'll tell you.", verifying)
        listOf(
            verifying.copy(isOffline = true),
            verifying.copy(rides = listOf(MatchedRide(RideStatus.PENDING, listOf(tram4)))),
        ).forEach { assertEquals("Waiting for internet", it.statusCopy().title) }
    }

    @Test
    fun anEndedJourneyHasRewardsOrAReason() {
        val rejected = listOf(
            RejectedRide(tram4.vehicle, RideRejectionReason.STILL_ON_BOARD, 1L, 2L),
            RejectedRide(tram10.vehicle, RideRejectionReason.STILL_ON_BOARD, 3L, 4L),
            RejectedRide(null, RideRejectionReason.FAKE_LOCATION, 5L, 6L),
        )
        val ended = tracking().copy(
            phase = OngoingJourneyPhase.Ended.NothingVerified(60_000L, rejected),
            path = listOf(1L, 2L).map { JourneyPathPoint(GeoPoint(60.17, 24.94), it) },
        )

        assertCopy(
            "Your rewards are ready",
            "See them on your map.",
            tracking().copy(phase = OngoingJourneyPhase.Ended.Accepted(60_000L, "journey")),
        )
        assertCopy(
            "This one didn't count",
            "You finished while the tram was between stops. Your phone was using a mock location. " +
                "Your path is on the map, and nothing was saved.",
            ended,
        )
        assertCopy(
            "This one didn't count",
            "No HSL vehicle moved along with you. Nothing was saved.",
            tracking().copy(phase = OngoingJourneyPhase.Ended.NothingVerified(60_000L)),
        )
    }

    private fun assertCopy(title: String, text: String, journey: OngoingJourney) =
        assertEquals(OngoingJourneyStatusCopy(title, text), journey.statusCopy())

    private fun riding(journey: OngoingJourney): OngoingJourneyStatus.Riding {
        assertTrue("${journey.status}", journey.status is OngoingJourneyStatus.Riding)
        return journey.status as OngoingJourneyStatus.Riding
    }

    private fun tracking(vararg rides: MatchedRide) = OngoingJourney(
        id = "ongoing-1",
        startedAtEpochMillis = 1_000L,
        phase = OngoingJourneyPhase.Tracking(),
        rides = rides.toList(),
        location = PlayerLocationStatus.AVAILABLE,
    )

    private fun onBoard(nextStop: VehicleTripStop? = null, currentStop: VehicleTripStop? = null) =
        tracking(MatchedRide(RideStatus.ONGOING, listOf(tram4))).copy(
            currentVehicle = LiveVehicle(
                id = LiveVehicleId(1, 4),
                mode = TransitMode.TRAM,
                routeId = "HSL:1004",
                routeName = "4",
                directionId = 0,
                position = GeoPoint(60.17, 24.94),
                positionSource = VehiclePositionSource.GPS,
                positionAtEpochMillis = 10_000L,
                currentStopId = currentStop?.location?.id,
                nextStopId = nextStop?.location?.id,
                trip = VehicleTrip("trip-4", LocalDate.of(2026, 12, 27), listOf(stopA, stopB, stopC)),
            ),
        )

    private fun notSure(status: RideStatus, vararg options: Ride) =
        MatchedRide(status, listOfNotNull(MatchedRide(status, options.toList()).unsureRide()))

    private fun ride(route: String, vararg stops: VehicleTripStop, mode: TransitMode = TransitMode.TRAM) = Ride(
        vehicle = RideVehicle(
            id = LiveVehicleId(1, route.hashCode()),
            mode = mode,
            routeId = "HSL:$route",
            routeName = route,
            directionId = 0,
            tripId = null,
            serviceDate = null,
        ),
        stops = stops.mapIndexed { index, stop -> RideStop(stop, index * 60_000L) },
    )

    private fun tripStop(id: String, name: String) = VehicleTripStop(
        location = TransitLocation(
            id = id,
            name = name,
            position = GeoPoint(60.17, 24.94),
            kind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.TRAM),
        ),
        parentStation = null,
    )
}
