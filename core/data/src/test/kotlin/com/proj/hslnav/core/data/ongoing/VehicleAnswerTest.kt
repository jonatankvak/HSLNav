package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Trains are named after their route, and their stops are platforms such as "Pasila-K". */
class VehicleAnswerTest {
    @Test
    fun theChosenTrainStaysWhenTheOtherOneServedTheSameStationsInTheEnd() {
        val asked = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila"))
        val chosen = VehicleAnswer(question(asked), chosen = vehicleId("I"))

        val finished = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila", "Ilmala"))

        assertEquals("I", finished.answered(chosen).routeName())
    }

    @Test
    fun notSureStaysWhenBothTrainsServedTheSameStationsInTheEnd() {
        val asked = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila"))
        val notSure = VehicleAnswer(question(asked), chosen = null)

        val finished = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila", "Ilmala")).answered(notSure)

        assertNull(finished.routeName())
        assertEquals(TransitMode.COMMUTER_RAIL, finished.options.single().mode)
        assertEquals(setOf("Pasila", "Ilmala"), finished.options.single().transitLocationIds)
    }

    @Test
    fun theAnswerStaysWhenAnotherTrainWithTheSameStationsBecomesTheBetterMatch() {
        val k = train("K", "Pasila", "Kapyla")
        val alongside = train("T", "Pasila", "Kapyla")
        val i = train("I", "Pasila", "Ilmala")
        val question = question(ride(k, alongside, i))
        assertEquals(listOf("K", "I"), question.options.map { it.vehicle?.routeName })

        val later = ride(alongside, k, i)

        assertEquals("K", later.answered(VehicleAnswer(question, vehicleId("K"))).routeName())
        val notSure = later.answered(VehicleAnswer(question, chosen = null))
        assertEquals(emptyList<VehicleQuestion>(), listOf(notSure).questions())
        assertEquals(setOf("Pasila"), notSure.options.single().transitLocationIds)
    }

    @Test
    fun aTrainWithTheSameStationsStandsInWhenTheOfferedOneIsNoLongerPossible() {
        val question = question(
            ride(train("K", "Pasila", "Kapyla"), train("T", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala")),
        )
        assertEquals(listOf("K", "I"), question.options.map { it.vehicle?.routeName })

        listOf(RideStatus.ONGOING, RideStatus.VERIFIED).forEach { status ->
            val later = ride(
                train("I", "Pasila", "Ilmala"),
                train("T", "Pasila", "Kapyla", "Oulunkyla"),
                status = status,
            )

            val notSure = later.answered(VehicleAnswer(question, chosen = null))
            assertEquals(emptyList<VehicleQuestion>(), listOf(notSure).questions())
            assertEquals(setOf("Pasila"), notSure.options.single().transitLocationIds)
            assertEquals("T", later.answered(VehicleAnswer(question, vehicleId("K"))).routeName())
            assertEquals("I", later.answered(VehicleAnswer(question, vehicleId("I"))).routeName())
        }
    }

    @Test
    fun thePlayerIsAskedAgainOnlyAboutTheTrainsThatAreLeftWhenTheyWentDifferentWays() {
        listOf(RideStatus.ONGOING, RideStatus.VERIFIED).forEach { status ->
            val sameWay = ride(
                train("I", "Pasila", "Ilmala"),
                train("T", "Pasila", "Kapyla", "Oulunkyla"),
                train("U", "Pasila", "Kapyla", "Oulunkyla"),
                status = status,
            )
            assertEquals("T", sameWay.answered(choseKNotI()).routeName())

            val askedAgain = differentWays(status).answered(choseKNotI())
            assertEquals(listOf("T", "U"), question(askedAgain).options.map { it.vehicle?.routeName })
            assertEquals(setOf("Pasila", "Kapyla"), askedAgain.sharedRide()?.transitLocationIds)

            val withNewTrain = ride(
                train("I", "Pasila", "Ilmala"),
                train("T", "Pasila", "Kapyla"),
                train("P", "Pasila", "Huopalahti"),
                status = status,
            )
            val askedAboutNewTrain = question(withNewTrain.answered(choseKNotI()))
            assertEquals(listOf("T", "P"), askedAboutNewTrain.options.map { it.vehicle?.routeName })
        }
    }

    @Test
    fun theSecondAnswerIsOnlyAboutTheTrainsTheFirstOneLeft() {
        listOf(RideStatus.ONGOING, RideStatus.VERIFIED).forEach { status ->
            val ride = differentWays(status)
            val secondQuestion = question(ride.answered(choseKNotI()))

            val notSure = ride.answered(choseKNotI(), VehicleAnswer(secondQuestion, chosen = null))
            assertNull(notSure.routeName())
            assertEquals(setOf("Pasila", "Kapyla"), notSure.options.single().transitLocationIds)

            val choseU = ride.answered(choseKNotI(), VehicleAnswer(secondQuestion, vehicleId("U")))
            assertEquals("U", choseU.routeName())
        }
    }

    @Test
    fun theSecondAnswerCountsAlsoWhenATurnedDownTrainStartedTheRideMuchEarlier() {
        fun rideWith(vararg others: Ride) = ride(train("I", "Pasila", "Ilmala"), *others)
        val question = question(
            rideWith(
                train("K", "Pasila", "Kapyla", startMinute = 12),
                train("T", "Pasila", "Kapyla", startMinute = 12),
            ),
        )
        val choseK = VehicleAnswer(question, vehicleId("K"))
        val later = rideWith(
            train("T", "Pasila", "Kapyla", "Oulunkyla", startMinute = 12),
            train("U", "Pasila", "Kapyla", "Malmi", startMinute = 12),
        )

        val choseU = VehicleAnswer(question(later.answered(choseK)), vehicleId("U"))

        assertEquals("U", later.answered(choseK, choseU).routeName())
    }

    @Test
    fun aTurnedDownTrainNeverStandsIn() {
        val ride = differentWays(RideStatus.VERIFIED)
        val choseTNotU = VehicleAnswer(question(ride.answered(choseKNotI())), vehicleId("T"))
        val i = train("I", "Pasila", "Ilmala")
        val u = train("U", "Pasila", "Kapyla", "Malmi")

        val bothTurnedDown = ride(i, u)
        assertEquals(bothTurnedDown, bothTurnedDown.answered(choseKNotI(), choseTNotU))
        val choseUAfterAll = VehicleAnswer(question(bothTurnedDown), vehicleId("U"))
        assertEquals("U", bothTurnedDown.answered(choseKNotI(), choseTNotU, choseUAfterAll).routeName())

        val firstChoiceIsBack = ride(i, u, train("K", "Pasila", "Kapyla", "Oulunkyla"))
        assertEquals("K", firstChoiceIsBack.answered(choseKNotI(), choseTNotU).routeName())
    }

    @Test
    fun anEarlierNotSureNoLongerCountsWhenThePlayerHasTurnedDownEveryTrainThatIsLeft() {
        val asked = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val notSure = VehicleAnswer(question(asked), chosen = null)
        val withNewTrain = asked.copy(options = asked.options + train("P", "Pasila", "Huopalahti"))
        val choseP = VehicleAnswer(question(withNewTrain.answered(notSure)), vehicleId("P"))

        assertEquals("P", withNewTrain.answered(notSure, choseP).routeName())
        assertEquals(asked, asked.answered(notSure, choseP))
    }

    @Test
    fun theChosenTrainCountsWhenItIsPossibleAgainAfterNotSureAboutTheOthers() {
        listOf(RideStatus.ONGOING, RideStatus.VERIFIED).forEach { status ->
            val withoutK = differentWays(status)
            val notSure = VehicleAnswer(question(withoutK.answered(choseKNotI())), chosen = null)
            val withK = withoutK.copy(options = withoutK.options + train("K", "Pasila", "Kapyla", "Oulunkyla"))

            assertEquals("K", withK.answered(choseKNotI(), notSure).routeName())
        }
    }

    /** The first question showed K for K, T and U, which had served the same stations. */
    private fun choseKNotI() = VehicleAnswer(
        question(
            ride(
                train("K", "Pasila", "Kapyla"),
                train("T", "Pasila", "Kapyla"),
                train("U", "Pasila", "Kapyla"),
                train("I", "Pasila", "Ilmala"),
            ),
        ),
        chosen = vehicleId("K"),
    )

    /** K is no longer possible. I is the best match, but was turned down. */
    private fun differentWays(status: RideStatus) = ride(
        train("I", "Pasila", "Ilmala"),
        train("T", "Pasila", "Kapyla", "Oulunkyla"),
        train("U", "Pasila", "Kapyla", "Malmi"),
        status = status,
    )

    @Test
    fun aTrainThatIsOnlyBehindStandsInUntilTheRideIsOver() {
        val asked = ride(train("K", "Pasila", "Kapyla"), train("T", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val choseK = VehicleAnswer(question(asked), vehicleId("K"))
        val behind = train("T", "Pasila", "Kapyla")
        val ahead = train("P", "Pasila", "Kapyla", "Oulunkyla")
        val onBoard = ride(behind, ahead, status = RideStatus.ONGOING)

        assertEquals("T", onBoard.answered(choseK).routeName())
        val over = onBoard.copy(status = RideStatus.VERIFIED)
        assertEquals(over, over.answered(choseK))
        val aheadOnDifferentWays = onBoard.copy(options = onBoard.options + train("U", "Pasila", "Kapyla", "Malmi"))
        assertEquals(aheadOnDifferentWays, aheadOnDifferentWays.answered(choseK))
    }

    @Test
    fun notSureNoLongerMattersWhenOnlyOneChoiceIsLeft() {
        val k = train("K", "Pasila", "Kapyla")
        val t = train("T", "Pasila", "Kapyla")
        val notSure = VehicleAnswer(question(ride(k, t, train("I", "Pasila", "Ilmala"))), chosen = null)

        assertEquals("K", ride(k).answered(notSure).routeName())
        assertEquals("both had the same stations", "K", ride(k, t).answered(notSure).routeName())
    }

    @Test
    fun aTrainThatWasNotOfferedIsAskedAboutAgain() {
        val notSure = VehicleAnswer(question(ride(train("K", "Pasila"), train("I", "Ilmala"))), chosen = null)

        val withNewTrain = ride(train("K", "Pasila"), train("I", "Ilmala"), train("P", "Huopalahti"))

        val askedAgain = question(withNewTrain.answered(notSure))
        assertEquals(listOf("K", "I", "P"), askedAgain.options.map { it.vehicle?.routeName })
    }

    @Test
    fun aTrainThatIsOnlyBehindIsNoReasonToAskDuringTheRide() {
        val ahead = train("K", "Pasila", "Ilmala")
        val behind = ride(ahead, train("I", "Pasila"), status = RideStatus.ONGOING)
        val elsewhere = ride(ahead, train("I", "Pasila", "Kapyla"), status = RideStatus.ONGOING)

        assertEquals(emptyList<VehicleQuestion>(), listOf(behind).questions())
        assertEquals(1, listOf(elsewhere).questions().size)
        assertEquals("the ride is over", 1, listOf(behind.copy(status = RideStatus.VERIFIED)).questions().size)
    }

    @Test
    fun aTrainThatIsOnlyBehindOneOfTheOfferedTrainsIsNoReasonToAskAgainDuringTheRide() {
        val asked = ride(
            train("K", "Pasila", "Kapyla"),
            train("T", "Pasila", "Kapyla"),
            train("I", "Pasila", "Ilmala"),
            status = RideStatus.ONGOING,
        )
        val notSure = VehicleAnswer(question(asked), chosen = null)

        val later = ride(
            train("K", "Pasila", "Kapyla", "Oulunkyla"),
            train("T", "Pasila", "Kapyla"),
            train("I", "Pasila", "Ilmala", "Huopalahti"),
            status = RideStatus.ONGOING,
        )
        val ahead = later.copy(options = later.options + train("P", "Pasila", "Kapyla", "Oulunkyla", "Malmi"))
        val elsewhere = later.copy(options = later.options + train("P", "Pasila", "Leppavaara"))

        listOf(later, ahead).forEach {
            assertEquals(emptyList<VehicleQuestion>(), listOf(it.answered(notSure)).questions())
        }
        assertEquals(1, listOf(elsewhere.answered(notSure)).questions().size)
        val finished = later.copy(status = RideStatus.VERIFIED)
        assertEquals("the ride is over", 1, listOf(finished.answered(notSure)).questions().size)
    }

    @Test
    fun anAnswerIsNotUsedForTheNextRideWithTheSameTrains() {
        val first = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val next = ride(
            train("K", "Pasila", "Kapyla", startMinute = 8),
            train("I", "Pasila", "Ilmala", startMinute = 8),
        )
        val matches = RideMatches(listOf(first, next), rejected = emptyList(), vehiclesToFollow = emptySet())

        listOf(null, vehicleId("I")).forEach { chosen ->
            val firstAnswered = matches.withAnswers(listOf(VehicleAnswer(question(first), chosen)))
            assertEquals(listOf(question(next)), firstAnswered.rides.questions())
            assertEquals(next, firstAnswered.rides.last())

            val nextAnswered = matches.withAnswers(listOf(VehicleAnswer(question(next), chosen)))
            assertEquals(listOf(question(first)), nextAnswered.rides.questions())
        }
    }

    @Test
    fun anAnswerIsNotUsedForTheRideBeforeWhenItsOwnRideNoLongerCounts() {
        val first = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val matches = RideMatches(listOf(first), rejected = emptyList(), vehiclesToFollow = emptySet())
        fun nextRide(startMinute: Int, vararg routes: String) =
            ride(*routes.map { train(it, "Kapyla", "Station of $it", startMinute = startMinute) }.toTypedArray())
        val nextAnswers = listOf(1, 8).flatMap { startMinute ->
            listOf(
                VehicleAnswer(question(nextRide(startMinute, "T", "K")), vehicleId("T")),
                VehicleAnswer(question(nextRide(startMinute, "K", "I")), vehicleId("I")),
            )
        }

        nextAnswers.forEach { next ->
            listOf(vehicleId("K"), null).forEach { chosen ->
                val answer = VehicleAnswer(question(first), chosen)
                assertEquals(matches.withAnswers(listOf(answer)), matches.withAnswers(listOf(answer, next)))
            }
        }
    }

    @Test
    fun aTurnedDownTrainIsOnlyAskedAboutAgainWhenNoOtherTrainOfTheAnswersIsLeft() {
        val i = train("I", "Pasila", "Ilmala")
        val p = train("P", "Pasila", "Huopalahti")
        val withNewTrain = ride(i, train("T", "Pasila", "Kapyla"), p)
        val notSureAboutTOrP = VehicleAnswer(question(withNewTrain.answered(choseKNotI())), chosen = null)

        assertEquals("P", ride(i, p).answered(choseKNotI(), notSureAboutTOrP).routeName())
        assertEquals("P was never offered", ride(i, p), ride(i, p).answered(choseKNotI()))
    }

    @Test
    fun anAnswerIsNotUsedForTheNextRideWhenItsOwnRideHasBecomeClear() {
        val asked = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val clear = ride(train("K", "Pasila", "Kapyla"))
        val next = ride(
            train("K", "Pasila", "Kapyla", startMinute = 8),
            train("I", "Pasila", "Ilmala", startMinute = 8),
        )
        val matches = RideMatches(listOf(clear, next), rejected = emptyList(), vehiclesToFollow = emptySet())

        val answered = matches.withAnswers(listOf(VehicleAnswer(question(asked), chosen = null)))

        assertEquals(listOf(clear, next), answered.rides)
    }

    @Test
    fun aTrainThatIsOnlyBehindIsNotReportedAsUndecidedDuringTheRide() {
        fun undecidedCount(ride: MatchedRide) = RideMatches(listOf(ride), emptyList(), emptySet())
            .toDiagnosticEvent("id", "TRACKING", RideLog(emptyList(), emptyList(), emptyList(), 0L, false), 0L)
            .undecidedCount
        val behind = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila"), status = RideStatus.ONGOING)
        val elsewhere = ride(train("K", "Pasila", "Ilmala"), train("I", "Kapyla"), status = RideStatus.ONGOING)

        assertEquals(0, undecidedCount(behind))
        assertEquals(1, undecidedCount(elsewhere))
        assertEquals(1, undecidedCount(behind.copy(status = RideStatus.PENDING)))
        assertEquals(1, undecidedCount(behind.copy(status = RideStatus.VERIFIED)))
    }

    @Test
    fun aRideWithNothingSharedIsDroppedDuringTheJourneyAndTheOthersStay() {
        val sure = ride(train("U", "Kamppi", "Pasila"))
        val unsure = ride(train("K", "Kapyla", startMinute = 9), train("I", "Ilmala", startMinute = 9))
        val matches = RideMatches(listOf(sure, unsure), rejected = emptyList(), vehiclesToFollow = emptySet())

        val answered = matches.withAnswers(listOf(VehicleAnswer(question(unsure), chosen = null)))

        assertEquals(listOf(sure), answered.rides)
        assertEquals(listOf(RideRejectionReason.NOTHING_SHARED), answered.rejected.map { it.reason })
    }

    @Test
    fun aRideWithNothingSharedYetIsKeptUntilItIsOver() {
        val asked = ride(train("K", "Kapyla"), train("I", "Ilmala"), status = RideStatus.ONGOING)
        val notSure = VehicleAnswer(question(asked), chosen = null)

        listOf(RideStatus.ONGOING, RideStatus.PENDING).forEach { status ->
            val kept = asked.copy(status = status).answered(notSure)
            assertEquals(status, kept.status)
            assertNull("no station counts yet", kept.sharedRide())
            assertTrue(kept.options.all { it.vehicle == null })
            assertEquals(TransitMode.COMMUTER_RAIL, kept.sharedMode)
            assertEquals(emptyList<VehicleQuestion>(), listOf(kept).questions())
        }

        val shared = ride(
            train("K", "Kapyla", "Huopalahti"),
            train("I", "Ilmala", "Huopalahti"),
            status = RideStatus.ONGOING,
        )
        assertEquals(setOf("Huopalahti"), shared.answered(notSure).options.single().transitLocationIds)

        val over = RideMatches(listOf(asked.copy(status = RideStatus.VERIFIED)), emptyList(), emptySet())
            .withAnswers(listOf(notSure))
        assertEquals(emptyList<MatchedRide>(), over.rides)
        assertEquals(listOf(RideRejectionReason.NOTHING_SHARED), over.rejected.map { it.reason })
    }

    private fun question(ride: MatchedRide): VehicleQuestion = listOf(ride).questions().single()

    private fun MatchedRide.answered(vararg answers: VehicleAnswer): MatchedRide {
        val answered = RideMatches(listOf(this), rejected = emptyList(), vehiclesToFollow = emptySet())
            .withAnswers(answers.toList())
        assertTrue(answered.rejected.isEmpty())
        return answered.rides.single()
    }

    private fun MatchedRide.routeName(): String? = checkNotNull(sharedRide()).vehicle?.routeName

    private fun ride(vararg options: Ride, status: RideStatus = RideStatus.VERIFIED) =
        MatchedRide(status, options.toList())

    private fun train(route: String, vararg stations: String, startMinute: Int = 0) = Ride(
        vehicle = RideVehicle(
            id = vehicleId(route),
            mode = TransitMode.COMMUTER_RAIL,
            routeId = "HSL:$route",
            routeName = route,
            directionId = 0,
            tripId = null,
            serviceDate = null,
        ),
        stops = stations.mapIndexed { index, station ->
            RideStop(platform(route, station), (startMinute + index) * 60_000L)
        },
    )

    private fun vehicleId(route: String) = LiveVehicleId(operatorId = 90, vehicleNumber = route.single().code)

    private fun platform(route: String, station: String) = VehicleTripStop(
        location = location("$station-$route", TransitLocationKind.STOP),
        parentStation = location(station, TransitLocationKind.STATION),
    )

    private fun location(id: String, kind: TransitLocationKind) = TransitLocation(
        id = id,
        name = id,
        position = GeoPoint(latitude = 60.2, longitude = 24.93),
        kind = kind,
        modes = setOf(TransitMode.COMMUTER_RAIL),
    )
}
