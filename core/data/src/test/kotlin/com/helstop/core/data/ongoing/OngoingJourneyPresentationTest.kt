package com.helstop.core.data.ongoing

import com.helstop.core.model.GeoPoint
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
import com.helstop.core.model.VehicleTripStop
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
    fun vehicleQuestionNamesTheModeAndTellsChoicesOfTheSameRouteApart() {
        val tram4 = Ride(rideVehicle(TransitMode.TRAM, "4", 1), listOf(RideStop(stopA, 1L), RideStop(stopB, 2L)))
        val tram10 = Ride(rideVehicle(TransitMode.TRAM, "10", 2), listOf(RideStop(stopA, 1L), RideStop(stopC, 2L)))
        val question = VehicleQuestion(MatchedRide(RideStatus.ONGOING, listOf(tram4, tram10)))

        assertEquals("Which tram are you on?", question.title)
        assertEquals(listOf("Tram 4", "Tram 10"), question.labels())

        val tram4Alt = Ride(rideVehicle(TransitMode.TRAM, "4", 3), listOf(RideStop(stopA, 1L), RideStop(stopC, 2L)))
        val sameRoute = VehicleQuestion(MatchedRide(RideStatus.ONGOING, listOf(tram4, tram4Alt)))
        assertEquals("Which tram are you on?", sameRoute.title)
        assertEquals(listOf("Tram 4 · to Kauppatori", "Tram 4 · to Katajanokka"), sameRoute.labels())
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
        assertEquals(listOf("Tram 4 or 7", "Tram 10"), twoRoutes.labels())
        assertEquals(
            listOf(listOf(1, 3), listOf(5)),
            twoRoutes.choices().map { option -> option.choice.vehicleIds.map { it.vehicleNumber } },
        )

        assertEquals(listOf("Tram 4 or 7", "Tram 10"), question(tram7, tram10, tram4).labels())
        assertEquals(
            listOf("Tram 4, 7 or 10"),
            question(tram4, toKauppatori(TransitMode.TRAM, "10", 6), tram7).labels(),
        )
        assertEquals(listOf("Bus 20 or tram 4", "Tram 10"), question(tram4, bus20, tram10).labels())

        val sameRouteTwice = question(tram4, coupled, tram10)
        assertEquals(listOf("Tram 4", "Tram 10"), sameRouteTwice.labels())

        val alsoElsewhere = question(tram4, tram7, tram10.copy(vehicle = rideVehicle(TransitMode.TRAM, "7", 8)))
        assertEquals(
            listOf("Tram 4 or 7 · to Kauppatori", "Tram 7 · to Katajanokka"),
            alsoElsewhere.labels(),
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
            question.labels(),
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

        listOf(question(tram4, tram10), question(tram10, tram4)).forEach { question ->
            assertEquals(listOf("Tram 4", "Tram 10"), question.labels())
            assertEquals("Which tram are you on?", question.title)
        }
        listOf(question(tram4, other4), question(other4, tram4)).forEach { question ->
            assertEquals(listOf("Tram 4 · to Kauppatori", "Tram 4 · to Katajanokka"), question.labels())
        }
        listOf(question(tram4, bus2, tram10), question(tram10, tram4, bus2)).forEach { question ->
            assertEquals(listOf("Bus 2 or tram 10", "Tram 4"), question.labels())
        }
        assertEquals(
            "the best two",
            listOf("Tram 4 · to Katajanokka", "Tram 10"),
            question(tram10, other4, tram4).choices(maxCount = 2).map { it.label() },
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
            question.choices().map(VehicleOption::shortLabel),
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
    fun droppedRideNoticesNameEachReasonOnceAndUseVehicleWhenKnown() {
        val tooSlow = RejectedRide(null, RideRejectionReason.NOT_CLEARLY_ON_BOARD, 1L, 2L)
        val noLaterStop = RejectedRide(null, RideRejectionReason.NO_LATER_STOP, 3L, 4L)
        val bus24 = RejectedRide(
            rideVehicle(TransitMode.BUS, "24", 7),
            RideRejectionReason.STILL_ON_BOARD,
            5L,
            6L,
        )
        val rejected = listOf(tooSlow, noLaterStop, tooSlow.copy(startedAtEpochMillis = 8L), bus24)
        val notices = listOf(
            DroppedRideNotice("One ride didn't count", "It was too slow to tell if you were on board."),
            DroppedRideNotice("One ride didn't count", "You didn't reach another stop with it."),
            DroppedRideNotice("Bus 24 didn't count", "You finished while the bus was between stops."),
        )

        assertEquals(notices, rejected.toDroppedRideNotices())
    }

    @Test
    fun passedStopsKeepsOnlySharedStopsForUndecidedRides() {
        val tram4 = Ride(rideVehicle(TransitMode.TRAM, "4", 1), listOf(RideStop(stopA, 1L), RideStop(stopB, 2L)))
        val tram10 = Ride(rideVehicle(TransitMode.TRAM, "10", 2), listOf(RideStop(stopA, 1L), RideStop(stopC, 2L)))
        val journey = baseJourney(rides = listOf(MatchedRide(RideStatus.ONGOING, listOf(tram4, tram10))))

        assertEquals(listOf("HSL:1"), journey.passedStops().map { it.location.id })
    }

    @Test
    fun everyReasonIsASentenceAndNamesTheVehicleWhenItIsKnown() {
        val vehicle = rideVehicle(TransitMode.BUS, "550", 9)
        RideRejectionReason.entries.forEach { reason ->
            listOf(vehicle, null).forEach { rideVehicle ->
                val text = RejectedRide(rideVehicle, reason, 1L, 2L).reasonText()
                assertTrue("$reason: $text", text.endsWith(".") && text.first().isUpperCase())
            }
        }
        fun lost(mode: TransitMode) =
            RejectedRide(rideVehicle(mode, "1", 1), RideRejectionReason.NOT_LEFT_AT_STOP, 1L, 2L)
        assertEquals("We lost the bus between two stops.", lost(TransitMode.BUS).reasonText())
        assertEquals("We lost the vehicle between two stops.", lost(TransitMode.COMMUTER_RAIL).reasonText())
        assertEquals("We lost the vehicle between two stops.", lost(TransitMode.BUS).copy(vehicle = null).reasonText())
        assertEquals(
            listOf(DroppedRideNotice("Bus 1 didn't count", "We lost the bus between two stops.")),
            listOf(lost(TransitMode.BUS)).toDroppedRideNotices(),
        )
    }

    @Test
    fun elapsedFormattingSupportsMinutesAndHours() {
        assertEquals("0:00", formatOngoingElapsed(0L))
        assertEquals("12:48", formatOngoingElapsed((12 * 60 + 48) * 1_000L))
        assertEquals("1:05:09", formatOngoingElapsed((3_600 + 5 * 60 + 9) * 1_000L))
    }

    private fun VehicleQuestion.labels(): List<String> = choices().map { it.label() }

    private fun VehicleOption.label(): String = listOfNotNull(routes, stops).joinToString(" · ")

    private fun baseJourney(
        phase: OngoingJourneyPhase = OngoingJourneyPhase.Tracking(),
        rides: List<MatchedRide> = emptyList(),
    ) = OngoingJourney(
        id = "ongoing-1",
        startedAtEpochMillis = 1_000L,
        phase = phase,
        rides = rides,
        location = PlayerLocationStatus.AVAILABLE,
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
