package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OngoingJourneyPresentationTest {

    private val stopA = tripStop("HSL:1", "Lasipalatsi")
    private val stopB = tripStop("HSL:2", "Kauppatori")
    private val stopC = tripStop("HSL:3", "Katajanokka")

    @Test
    fun trackingWithCurrentVehicleShowsVehicleAndNextStop() {
        val vehicle = LiveVehicle(
            id = LiveVehicleId(1, 401),
            mode = TransitMode.TRAM,
            routeId = "HSL:1004",
            routeName = "4",
            directionId = 0,
            position = GeoPoint(60.17, 24.94),
            positionSource = VehiclePositionSource.GPS,
            positionAtEpochMillis = 10_000L,
            currentStopId = stopA.location.id,
            nextStopId = stopB.location.id,
            trip = VehicleTrip("trip-4", LocalDate.of(2026, 12, 27), listOf(stopA, stopB, stopC)),
        )
        val journey = baseJourney(currentVehicle = vehicle)

        assertEquals("Tram 4, next stop Kauppatori", journey.statusCopy().title)
    }

    @Test
    fun locationProblemsTakePriorityOverLookingState() {
        assertEquals(
            "Location permission needed",
            baseJourney(location = PlayerLocationStatus.PERMISSION_REQUIRED).statusCopy().title,
        )
        assertEquals(
            "Precise location needed",
            baseJourney(location = PlayerLocationStatus.APPROXIMATE_ONLY).statusCopy().title,
        )
        assertEquals(
            "Location is turned off",
            baseJourney(location = PlayerLocationStatus.TURNED_OFF).statusCopy().title,
        )
    }

    @Test
    fun offlineTrackingAndPendingVerificationExplainOfflineHold() {
        val offlineTracking = baseJourney(isOffline = true)
        assertTrue(offlineTracking.statusCopy().title.contains("No internet"))

        val pendingVerifying = baseJourney(
            phase = OngoingJourneyPhase.Verifying(finishedAtEpochMillis = 60_000L),
            isOffline = true,
        )
        assertEquals("Waiting to verify your journey", pendingVerifying.statusCopy().title)
        assertTrue(pendingVerifying.statusCopy().subtitle.orEmpty().contains("24 hours"))
    }

    @Test
    fun vehicleQuestionFormatsNaturalTwoVehiclePromptAndDisambiguatesSameRoute() {
        val tram4 = Ride(rideVehicle(TransitMode.TRAM, "4", 1), listOf(RideStop(stopA, 1L), RideStop(stopB, 2L)))
        val tram10 = Ride(rideVehicle(TransitMode.TRAM, "10", 2), listOf(RideStop(stopA, 1L), RideStop(stopC, 2L)))
        val question = VehicleQuestion(MatchedRide(RideStatus.ONGOING, listOf(tram4, tram10)))

        assertEquals("Tram 4 or tram 10?", question.promptTitle())
        assertEquals("Tram 4", question.optionLabel(tram4))
        assertEquals("Tram 10", question.optionLabel(tram10))

        val tram4Alt = Ride(rideVehicle(TransitMode.TRAM, "4", 3), listOf(RideStop(stopA, 1L), RideStop(stopC, 2L)))
        val sameRoute = VehicleQuestion(MatchedRide(RideStatus.ONGOING, listOf(tram4, tram4Alt)))
        assertEquals("Tram 4 · to Kauppatori", sameRoute.optionLabel(tram4))
        assertEquals("Tram 4 · to Katajanokka", sameRoute.optionLabel(tram4Alt))
    }

    @Test
    fun vehicleQuestionNamesEveryRouteBehindAChoice() {
        fun toKauppatori(mode: TransitMode, route: String, number: Int) =
            Ride(rideVehicle(mode, route, number), listOf(RideStop(stopA, 1L), RideStop(stopB, 2L)))
        val tram4 = toKauppatori(TransitMode.TRAM, "4", 1)
        val coupled = toKauppatori(TransitMode.TRAM, "4", 2)
        val tram7 = toKauppatori(TransitMode.TRAM, "7", 3)
        val bus20 = toKauppatori(TransitMode.BUS, "20", 4)
        val tram10 = Ride(rideVehicle(TransitMode.TRAM, "10", 5), listOf(RideStop(stopA, 1L), RideStop(stopC, 2L)))
        fun question(vararg rides: Ride) = VehicleQuestion(MatchedRide(RideStatus.ONGOING, rides.toList()))

        val twoRoutes = question(tram4, tram10, tram7)
        assertEquals("Which vehicle were you on?", twoRoutes.promptTitle())
        assertEquals(listOf("Tram 4 or 7", "Tram 10"), twoRoutes.options.map(twoRoutes::optionLabel))
        assertEquals(listOf(1, 3), twoRoutes.choiceOf(tram4).vehicleIds.map { it.vehicleNumber })

        val otherMatchFirst = question(tram7, tram10, tram4)
        assertEquals("Tram 4 or 7", otherMatchFirst.optionLabel(tram7))
        assertEquals(
            "Tram 4, 7 or 10",
            question(tram4, toKauppatori(TransitMode.TRAM, "10", 6), tram7).optionLabel(tram4),
        )
        assertEquals("Bus 20 or tram 4", question(tram4, bus20, tram10).optionLabel(tram4))

        val sameRouteTwice = question(tram4, coupled, tram10)
        assertEquals("Tram 4 or tram 10?", sameRouteTwice.promptTitle())
        assertEquals("Tram 4", sameRouteTwice.optionLabel(tram4))

        val alsoElsewhere = question(tram4, tram7, tram10.copy(vehicle = rideVehicle(TransitMode.TRAM, "7", 8)))
        assertEquals("Which vehicle were you on?", alsoElsewhere.promptTitle())
        assertEquals(
            listOf("Tram 4 or 7 · to Kauppatori", "Tram 7 · to Katajanokka"),
            alsoElsewhere.options.map(alsoElsewhere::optionLabel),
        )
    }

    @Test
    fun vehicleQuestionNamesTheFirstStopWhenTheSameRouteHasTheSameLastStop() {
        fun tram(route: String, number: Int, vararg stops: VehicleTripStop) = Ride(
            rideVehicle(TransitMode.TRAM, route, number),
            stops.mapIndexed { index, stop -> RideStop(stop, index * 60_000L) },
        )
        val fromStart = tram("4", 1, stopA, stopB, stopC)
        val fromSecondStop = tram("4", 2, stopB, stopC)
        val elsewhere = tram("4", 3, stopA, stopB)
        val question = VehicleQuestion(
            MatchedRide(RideStatus.ONGOING, listOf(fromStart, fromSecondStop, tram("7", 4, stopB, stopC), elsewhere)),
        )

        assertEquals(
            listOf(
                "Tram 4 · from Lasipalatsi to Katajanokka",
                "Tram 4 or 7 · from Kauppatori to Katajanokka",
                "Tram 4 · to Kauppatori",
            ),
            question.options.map(question::optionLabel),
        )
    }

    @Test
    fun choicesKeepTheirPlaceWhenAnotherVehicleFitsBetter() {
        fun ride(mode: TransitMode, route: String, number: Int, last: VehicleTripStop) =
            Ride(rideVehicle(mode, route, number), listOf(RideStop(stopA, 1L), RideStop(last, 2L)))
        val tram4 = ride(TransitMode.TRAM, "4", 1, stopB)
        val other4 = ride(TransitMode.TRAM, "4", 2, stopC)
        val tram10 = ride(TransitMode.TRAM, "10", 3, stopA)
        val bus2 = ride(TransitMode.BUS, "2", 4, stopA)
        fun question(vararg rides: Ride) = VehicleQuestion(MatchedRide(RideStatus.ONGOING, rides.toList()))
        fun VehicleQuestion.buttons(count: Int = options.size) = optionsToShow(count).map(::optionLabel)

        listOf(question(tram4, tram10), question(tram10, tram4)).forEach { question ->
            assertEquals(listOf("Tram 4", "Tram 10"), question.buttons())
            assertEquals("Tram 4 or tram 10?", question.promptTitle())
        }
        listOf(question(tram4, other4), question(other4, tram4)).forEach { question ->
            assertEquals(listOf("Tram 4 · to Kauppatori", "Tram 4 · to Katajanokka"), question.buttons())
        }
        listOf(question(tram4, bus2, tram10), question(tram10, tram4, bus2)).forEach { question ->
            assertEquals(listOf("Bus 2 or tram 10", "Tram 4"), question.buttons())
        }
        assertEquals(
            "the best two",
            listOf("Tram 4 · to Katajanokka", "Tram 10"),
            question(tram10, other4, tram4).buttons(2),
        )
    }

    @Test
    fun shortLabelsStartWithWhatTellsTheChoicesApart() {
        fun tram(route: String, number: Int, vararg stops: VehicleTripStop) = Ride(
            rideVehicle(TransitMode.TRAM, route, number),
            stops.mapIndexed { index, stop -> RideStop(stop, index * 60_000L) },
        )
        val question = VehicleQuestion(
            MatchedRide(
                RideStatus.ONGOING,
                listOf(
                    tram("4", 1, stopA, stopB, stopC),
                    tram("4", 2, stopB, stopC),
                    tram("7", 3, stopB, stopC),
                    tram("4", 4, stopA, stopB),
                    tram("10", 5, stopB),
                ),
            ),
        )

        assertEquals(
            listOf(
                "From Lasipalatsi to Katajanokka · tram 4",
                "From Kauppatori to Katajanokka · tram 4 or 7",
                "To Kauppatori · tram 4",
                "Tram 10",
            ),
            question.options.map(question::shortOptionLabel),
        )
    }

    @Test
    fun theLatestRideIsAskedAboutFirst() {
        fun question(route: String) = VehicleQuestion(
            MatchedRide(
                RideStatus.VERIFIED,
                listOf(stopB, stopC).mapIndexed { index, last ->
                    Ride(rideVehicle(TransitMode.TRAM, "$route$index", index), listOf(RideStop(last, 1L)))
                },
            ),
        )
        val questions = listOf(question("1"), question("2"))
        val verifying = OngoingJourneyPhase.Verifying(60_000L, questions)
        val asking = verifying.asking(questions)

        listOf(OngoingJourneyPhase.Tracking(questions), verifying, asking).forEach { phase ->
            assertEquals(questions, baseJourney(phase).questions)
            assertEquals(questions.last(), baseJourney(phase).activeQuestion)
        }
        assertEquals("Tram 20 or tram 21?", baseJourney(asking).statusCopy().title)
    }

    @Test
    fun anAnsweredQuestionLeavesTheOthersOpenAndTheLastOneEndsAsking() {
        val questions = listOf(1, 2).map { number ->
            VehicleQuestion(
                MatchedRide(
                    RideStatus.VERIFIED,
                    listOf(Ride(rideVehicle(TransitMode.TRAM, "4", number), listOf(RideStop(stopA, 1L)))),
                ),
            )
        }
        val asking = OngoingJourneyPhase.Verifying(60_000L).asking(questions)

        assertEquals(OngoingJourneyPhase.Asking(60_000L, questions[0]), asking.withQuestions(questions.take(1)))
        assertEquals(OngoingJourneyPhase.Verifying(60_000L), asking.withQuestions(emptyList()))
        val ended = OngoingJourneyPhase.Ended.NothingVerified(60_000L)
        assertEquals("nothing is asked after the end", ended, ended.withQuestions(questions))
    }

    @Test
    fun aJourneyStaysInItsPhaseWhileItsQuestionsChange() {
        val question = VehicleQuestion(
            MatchedRide(
                RideStatus.VERIFIED,
                listOf(Ride(rideVehicle(TransitMode.TRAM, "4", 1), listOf(RideStop(stopA, 1L)))),
            ),
        )
        val tracking = baseJourney()

        assertTrue(tracking.isInSamePhaseAs(baseJourney(OngoingJourneyPhase.Tracking(listOf(question)))))
        assertTrue(null.isInSamePhaseAs(null))
        assertFalse(tracking.isInSamePhaseAs(baseJourney(OngoingJourneyPhase.Verifying(60_000L))))
        assertFalse(tracking.isInSamePhaseAs(tracking.copy(id = "next")))
        assertFalse(tracking.isInSamePhaseAs(null))
    }

    @Test
    fun droppedRideNotesNameEachReasonOnce() {
        val tooSlow = RejectedRide(null, RideRejectionReason.NOT_CLEARLY_ON_BOARD, 1L, 2L)
        val noLaterStop = RejectedRide(null, RideRejectionReason.NO_LATER_STOP, 3L, 4L)
        val rejected = listOf(tooSlow, noLaterStop, tooSlow.copy(startedAtEpochMillis = 5L))
        val notes = listOf("Too slow to confirm you were on board", "Did not reach a later stop on the vehicle")

        assertEquals(notes, OngoingJourneyPhase.Ended.Accepted(60_000L, "journey", rejected).droppedRideNotes)
        assertEquals(notes, OngoingJourneyPhase.Ended.NothingVerified(60_000L, rejected).droppedRideNotes)
    }

    @Test
    fun endedJourneysTellWhetherThereIsSomethingToReveal() {
        assertEquals(
            "Journey ready to reveal",
            baseJourney(OngoingJourneyPhase.Ended.Accepted(60_000L, "journey")).statusCopy().title,
        )
        assertEquals(
            "No rides verified",
            baseJourney(OngoingJourneyPhase.Ended.NothingVerified(60_000L)).statusCopy().title,
        )
    }

    @Test
    fun passedStopsKeepsOnlySharedStopsForUndecidedRides() {
        val tram4 = Ride(rideVehicle(TransitMode.TRAM, "4", 1), listOf(RideStop(stopA, 1L), RideStop(stopB, 2L)))
        val tram10 = Ride(rideVehicle(TransitMode.TRAM, "10", 2), listOf(RideStop(stopA, 1L), RideStop(stopC, 2L)))
        val journey = baseJourney(rides = listOf(MatchedRide(RideStatus.ONGOING, listOf(tram4, tram10))))

        assertEquals(listOf("HSL:1"), journey.passedStops().map { it.location.id })
    }

    @Test
    fun afterNotSureThePlayerIsStillOnTheirRide() {
        val tram4 = Ride(rideVehicle(TransitMode.TRAM, "4", 1), listOf(RideStop(stopA, 1L), RideStop(stopB, 2L)))
        val tram10 = Ride(rideVehicle(TransitMode.TRAM, "10", 2), listOf(RideStop(stopA, 1L), RideStop(stopC, 2L)))
        val bus = tram10.copy(vehicle = rideVehicle(TransitMode.BUS, "20", 3), mode = TransitMode.BUS)
        fun notSure(vararg options: Ride, status: RideStatus = RideStatus.ONGOING) =
            baseJourney(
                rides = listOf(MatchedRide(status, listOfNotNull(MatchedRide(status, options.toList()).unsureRide()))),
            )

        val onBoard = notSure(tram4, tram10)
        assertEquals(OngoingJourneyStatusCopy("On your ride", "1 stop passed"), onBoard.statusCopy())
        assertEquals("No internet · Recording offline", onBoard.copy(isOffline = true).statusCopy().subtitle)
        assertEquals(TransitMode.TRAM, onBoard.currentMode)
        assertEquals("a tram or a bus", null, notSure(tram4, bus).currentMode)

        val gotOff = notSure(tram4, tram10, status = RideStatus.VERIFIED)
        assertEquals("Looking for your next ride", gotOff.statusCopy().title)
        assertEquals(null, gotOff.currentMode)
    }

    @Test
    fun everyRejectionReasonProducesReadableExplanation() {
        val vehicle = rideVehicle(TransitMode.BUS, "550", 9)
        RideRejectionReason.entries.forEach { reason ->
            val withVehicle = RejectedRide(vehicle, reason, 1L, 2L).explanationText()
            assertTrue("Expected vehicle prefix for $reason", withVehicle.startsWith("Bus 550 · "))
            val withoutVehicle = RejectedRide(null, reason, 1L, 2L).explanationText()
            assertTrue("Expected non-blank text for $reason", withoutVehicle.isNotBlank())
        }
    }

    @Test
    fun elapsedFormattingSupportsMinutesAndHours() {
        assertEquals("0:00", formatOngoingElapsed(0L))
        assertEquals("12:48", formatOngoingElapsed((12 * 60 + 48) * 1_000L))
        assertEquals("1:05:09", formatOngoingElapsed((3_600 + 5 * 60 + 9) * 1_000L))
    }

    private fun baseJourney(
        phase: OngoingJourneyPhase = OngoingJourneyPhase.Tracking(),
        location: PlayerLocationStatus = PlayerLocationStatus.AVAILABLE,
        isOffline: Boolean = false,
        currentVehicle: LiveVehicle? = null,
        rides: List<MatchedRide> = emptyList(),
    ) = OngoingJourney(
        id = "ongoing-1",
        startedAtEpochMillis = 1_000L,
        phase = phase,
        rides = rides,
        currentVehicle = currentVehicle,
        isOffline = isOffline,
        location = location,
    )

    private fun rideVehicle(mode: TransitMode, routeName: String, number: Int) = RideVehicle(
        id = LiveVehicleId(1, number),
        mode = mode,
        routeId = "HSL:$routeName",
        routeName = routeName,
        directionId = 0,
        tripId = "trip-$number",
        serviceDate = LocalDate.of(2026, 12, 27),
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
