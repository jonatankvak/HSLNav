package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.data.rides.rideMatches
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
import com.proj.hslnav.core.model.VehicleAnswer
import com.proj.hslnav.core.model.VehicleTripStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Trains are named after their route, and their stops are platforms such as "Pasila-K". */
class VehicleAnswerTest {
    @Test
    fun theChosenTrainStaysWhenTheOtherOneServedTheSameStationsInTheEnd() {
        val asked = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila"))
        val chosen = chose("I", question(asked))

        val finished = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila", "Ilmala"))

        assertEquals("I", finished.answered(chosen).routeName())
    }

    @Test
    fun notSureStaysWhenBothTrainsServedTheSameStationsInTheEnd() {
        val asked = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila"))
        val notSure = answer(question(asked), VehicleChoice.NotSure)

        val finished = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila", "Ilmala")).answered(notSure)

        assertNull(finished.routeName())
        assertEquals(TransitMode.COMMUTER_RAIL, finished.options.single().mode)
        assertEquals(setOf("Pasila", "Ilmala"), finished.options.single().transitLocationIds)
    }

    @Test
    fun theBestMatchGivesTheRouteWhileTheChosenTrainsHaveTheSameStations() {
        val k = train("K", "Pasila", "Kapyla")
        val alongside = train("T", "Pasila", "Kapyla")
        val i = train("I", "Pasila", "Ilmala")
        val question = question(ride(k, alongside, i))
        assertEquals(listOf("K", "I"), question.options.map { it.vehicle?.routeName })

        val later = ride(alongside, k, i)

        val answered = later.answered(chose("K", question))
        assertEquals("T", answered.routeName())
        assertEquals(emptyList<VehicleQuestion>(), answered.questions())
        val notSure = later.answered(answer(question, VehicleChoice.NotSure))
        assertEquals(emptyList<VehicleQuestion>(), notSure.questions())
        assertEquals(setOf("Pasila"), notSure.options.single().transitLocationIds)
    }

    @Test
    fun thePlayerIsAskedWhichOfTheChosenTrainsItWasOnceTheyWentDifferentWays() {
        val i = train("I", "Pasila", "Ilmala")
        val chosen = chose("K", question(ride(train("K", "Pasila", "Kapyla"), train("T", "Pasila", "Kapyla"), i)))
        assertEquals(listOf(vehicleId("K"), vehicleId("T")), chosen.chosen)

        listOf(RideStatus.ONGOING, RideStatus.VERIFIED).forEach { status ->
            val split = ride(
                train("K", "Pasila", "Kapyla", "Oulunkyla"),
                i,
                train("P", "Pasila", "Huopalahti"),
                train("T", "Pasila", "Kapyla", "Malmi"),
                status = status,
            )

            val secondQuestion = question(split.answered(chosen))
            assertEquals(listOf("K", "T"), secondQuestion.options.map { it.vehicle?.routeName })
            assertEquals("T", split.answered(chosen, chose("T", secondQuestion)).routeName())
            val notSure = split.answered(chosen, answer(secondQuestion, VehicleChoice.NotSure))
            assertEquals(setOf("Pasila", "Kapyla"), notSure.options.single().transitLocationIds)
        }
    }

    @Test
    fun aTrainThatAppearsLaterIsLeftOutWhileEveryChosenTrainIsPossible() {
        val k = train("K", "Pasila", "Kapyla")
        val t = train("T", "Pasila", "Kapyla")
        val i = train("I", "Pasila", "Ilmala")
        val chosen = chose("K", question(ride(k, t, i)))

        val withNewTrain = ride(train("P", "Pasila", "Huopalahti"), k, t, i)

        assertEquals(ride(k, t), withNewTrain.answered(chosen))
    }

    @Test
    fun onlySharedStationsCountWhileOneOfTheChosenTrainsIsBehind() {
        val i = train("I", "Pasila", "Ilmala")
        val chosen = chose("K", question(ride(train("K", "Pasila", "Kapyla"), train("T", "Pasila", "Kapyla"), i)))
        val ahead = train("K", "Pasila", "Kapyla", "Oulunkyla")
        val onBoard = ride(ahead, train("T", "Pasila", "Kapyla"), i, status = RideStatus.ONGOING).answered(chosen)

        assertEquals(emptyList<VehicleQuestion>(), onBoard.questions())
        assertEquals(setOf("Pasila", "Kapyla"), onBoard.sharedRide()?.transitLocationIds)
    }

    @Test
    fun anAnswerFromAnOlderVersionIsOnlyAboutTheTrainThePlayerSaw() {
        val old = VehicleAnswer(
            rideStartedAtEpochMillis = 0L,
            offered = listOf(listOf(vehicleId("K")), listOf(vehicleId("I"))),
            chosen = listOf(vehicleId("K")),
        )
        val t = train("T", "Pasila", "Kapyla")

        val later = ride(t, train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))

        assertEquals("K", later.answered(old).routeName())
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

            val notSure = later.answered(answer(question, VehicleChoice.NotSure))
            assertEquals(emptyList<VehicleQuestion>(), notSure.questions())
            assertEquals(setOf("Pasila"), notSure.options.single().transitLocationIds)
            assertEquals("T", later.answered(chose("K", question)).routeName())
            assertEquals("I", later.answered(chose("I", question)).routeName())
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

            val notSure = ride.answered(choseKNotI(), answer(secondQuestion, VehicleChoice.NotSure))
            assertNull(notSure.routeName())
            assertEquals(setOf("Pasila", "Kapyla"), notSure.options.single().transitLocationIds)

            val choseU = ride.answered(choseKNotI(), chose("U", secondQuestion))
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
        val choseK = chose("K", question)
        val later = rideWith(
            train("T", "Pasila", "Kapyla", "Oulunkyla", startMinute = 12),
            train("U", "Pasila", "Kapyla", "Malmi", startMinute = 12),
        )

        val choseU = chose("U", question(later.answered(choseK)))

        assertEquals("U", later.answered(choseK, choseU).routeName())
    }

    @Test
    fun aTurnedDownTrainNeverStandsIn() {
        val ride = differentWays(RideStatus.VERIFIED)
        val choseTNotU = chose("T", question(ride.answered(choseKNotI())))
        val i = train("I", "Pasila", "Ilmala")
        val u = train("U", "Pasila", "Kapyla", "Malmi")

        val bothTurnedDown = ride(i, u)
        assertEquals(bothTurnedDown, bothTurnedDown.answered(choseKNotI(), choseTNotU))
        val choseUAfterAll = chose("U", question(bothTurnedDown))
        assertEquals("U", bothTurnedDown.answered(choseKNotI(), choseTNotU, choseUAfterAll).routeName())

        val firstChoiceIsBack = ride(i, u, train("K", "Pasila", "Kapyla", "Oulunkyla"))
        assertEquals("K", firstChoiceIsBack.answered(choseKNotI(), choseTNotU).routeName())
    }

    @Test
    fun anEarlierNotSureNoLongerCountsWhenThePlayerHasTurnedDownEveryTrainThatIsLeft() {
        val asked = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val notSure = answer(question(asked), VehicleChoice.NotSure)
        val withNewTrain = asked.copy(options = asked.options + train("P", "Pasila", "Huopalahti"))
        val choseP = chose("P", question(withNewTrain.answered(notSure)))

        assertEquals("P", withNewTrain.answered(notSure, choseP).routeName())
        assertEquals(asked, asked.answered(notSure, choseP))
    }

    @Test
    fun theChosenTrainCountsWhenItIsPossibleAgainAfterNotSureAboutTheOthers() {
        val i = train("I", "Pasila", "Ilmala")
        val k = train("K", "Pasila", "Kapyla", "Oulunkyla")
        val onlyK = chose("K", question(ride(train("K", "Pasila", "Kapyla"), i)))

        listOf(RideStatus.ONGOING, RideStatus.VERIFIED).forEach { status ->
            val withoutK = differentWays(status)
            val withK = withoutK.copy(options = withoutK.options + k)
            fun notSureAfter(first: VehicleAnswer) =
                answer(question(withoutK.answered(first)), VehicleChoice.NotSure)

            assertEquals("K", withK.answered(onlyK, notSureAfter(onlyK)).routeName())
            val couldBeAnyOfThem = withK.answered(choseKNotI(), notSureAfter(choseKNotI()))
            assertEquals(setOf("Pasila", "Kapyla"), couldBeAnyOfThem.options.single().transitLocationIds)
        }
    }

    @Test
    fun theLaterAnswerCountsWhenTheTrainOfTheFirstOneIsPossibleAgain() {
        val i = train("I", "Pasila", "Ilmala")
        val k = train("K", "Pasila", "Kapyla")
        val t = train("T", "Pasila", "Malmi")
        val p = train("P", "Pasila", "Huopalahti")
        val choseK = chose("K", question(ride(k, i)))
        val choseT = chose("T", question(ride(i, t, p).answered(choseK)))

        assertEquals("T", ride(k, i, t, p).answered(choseK, choseT).routeName())
    }

    /** K, T and U had served the same stations, so they were one choice. */
    private fun choseKNotI() = chose(
        "K",
        question(
            ride(
                train("K", "Pasila", "Kapyla"),
                train("T", "Pasila", "Kapyla"),
                train("U", "Pasila", "Kapyla"),
                train("I", "Pasila", "Ilmala"),
            ),
        ),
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
        val choseK = chose("K", question(asked))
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
        val notSure = answer(question(ride(k, t, train("I", "Pasila", "Ilmala"))), VehicleChoice.NotSure)

        assertEquals("K", ride(k).answered(notSure).routeName())
        assertEquals("both had the same stations", "K", ride(k, t).answered(notSure).routeName())
    }

    @Test
    fun aTrainThatWasNotOfferedIsAskedAboutAgain() {
        val notSure = answer(question(ride(train("K", "Pasila"), train("I", "Ilmala"))), VehicleChoice.NotSure)

        val withNewTrain = ride(train("K", "Pasila"), train("I", "Ilmala"), train("P", "Huopalahti"))

        val askedAgain = question(withNewTrain.answered(notSure))
        assertEquals(listOf("K", "I", "P"), askedAgain.options.map { it.vehicle?.routeName })
    }

    @Test
    fun aTrainThatIsOnlyBehindIsNoReasonToAskDuringTheRide() {
        val ahead = train("K", "Pasila", "Ilmala")
        val behind = ride(ahead, train("I", "Pasila"), status = RideStatus.ONGOING)
        val elsewhere = ride(ahead, train("I", "Pasila", "Kapyla"), status = RideStatus.ONGOING)

        assertEquals(emptyList<VehicleQuestion>(), behind.questions())
        assertEquals(1, elsewhere.questions().size)
        assertEquals("the ride is over", 1, behind.copy(status = RideStatus.VERIFIED).questions().size)
    }

    @Test
    fun aTrainThatIsOnlyBehindOneOfTheOfferedTrainsIsNoReasonToAskAgainDuringTheRide() {
        val asked = ride(
            train("K", "Pasila", "Kapyla"),
            train("T", "Pasila", "Kapyla"),
            train("I", "Pasila", "Ilmala"),
            status = RideStatus.ONGOING,
        )
        val notSure = answer(question(asked), VehicleChoice.NotSure)

        val later = ride(
            train("K", "Pasila", "Kapyla", "Oulunkyla"),
            train("T", "Pasila", "Kapyla"),
            train("I", "Pasila", "Ilmala", "Huopalahti"),
            status = RideStatus.ONGOING,
        )
        val ahead = later.copy(options = later.options + train("P", "Pasila", "Kapyla", "Oulunkyla", "Malmi"))
        val elsewhere = later.copy(options = later.options + train("P", "Pasila", "Leppavaara"))

        listOf(later, ahead).forEach {
            assertEquals(emptyList<VehicleQuestion>(), it.answered(notSure).questions())
        }
        assertEquals(1, elsewhere.answered(notSure).questions().size)
        val finished = later.copy(status = RideStatus.VERIFIED)
        assertEquals("the ride is over", 1, finished.answered(notSure).questions().size)
    }

    @Test
    fun anAnswerIsNotUsedForTheNextRideWithTheSameTrains() {
        val first = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val next = ride(
            train("K", "Pasila", "Kapyla", startMinute = 8),
            train("I", "Pasila", "Ilmala", startMinute = 8),
        )
        val matches = rideMatches(first, next)

        listOf(VehicleChoice.NotSure, VehicleChoice.Vehicles(listOf(vehicleId("I")))).forEach { choice ->
            val firstAnswered = matches.with(answer(question(first), choice))
            assertEquals(listOf(question(next)), firstAnswered.questions)
            assertEquals(next, firstAnswered.answered.rides.last())

            val nextAnswered = matches.with(answer(question(next), choice))
            assertEquals(listOf(question(first)), nextAnswered.questions)
        }
    }

    @Test
    fun anAnswerIsNotUsedForTheRideBeforeWhenItsOwnRideNoLongerCounts() {
        val first = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val matches = rideMatches(first)
        fun nextRide(startMinute: Int, vararg routes: String) =
            ride(*routes.map { train(it, "Kapyla", "Station of $it", startMinute = startMinute) }.toTypedArray())
        val nextAnswers = listOf(1, 8).flatMap { startMinute ->
            listOf(
                chose("T", question(nextRide(startMinute, "T", "K"))),
                chose("I", question(nextRide(startMinute, "K", "I"))),
            )
        }

        nextAnswers.forEach { next ->
            listOf(VehicleChoice.Vehicles(listOf(vehicleId("K"))), VehicleChoice.NotSure).forEach { choice ->
                val answer = answer(question(first), choice)
                assertEquals(matches.with(answer).answered, matches.with(answer, next).answered)
            }
        }
    }

    @Test
    fun anAnswerIsForTheRideWithTheSameTrainsWhenTwoRidesStartAtTheSameTime() {
        val asked = ride(train("K", "Pasila", "Kapyla"), train("T", "Pasila", "Malmi"))
        val oneTrainShared = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val oneTrainMore = asked.copy(options = asked.options + train("I", "Pasila", "Ilmala"))
        val oneTrainLess = ride(train("K", "Pasila", "Kapyla"))

        listOf(oneTrainShared, oneTrainMore, oneTrainLess).forEach { other ->
            listOf(listOf(other, asked), listOf(asked, other)).forEach { rides ->
                val answered = rideMatches(*rides.toTypedArray())
                    .with(chose("T", question(asked))).answered

                assertEquals(other, answered.rides[rides.indexOf(other)])
                assertEquals("T", answered.rides[rides.indexOf(asked)].routeName())
            }
        }
    }

    @Test
    fun anAnswerStillCountsWhenTheStartOfItsRideMovesALittle() {
        fun longRide(startMinute: Int) = ride(
            train("K", "Pasila", *Array(40) { "K$it" }, startMinute = startMinute),
            train("I", "Pasila", *Array(40) { "I$it" }, startMinute = startMinute),
        )
        val chosen = chose("K", question(longRide(startMinute = 20)))

        listOf(10, 30).forEach { assertEquals("K", longRide(startMinute = it).answered(chosen).routeName()) }
        listOf(9, 31).forEach { assertEquals(longRide(it), longRide(it).answered(chosen)) }

        val rideBefore = ride(
            train("K", "Pasila", "Kapyla", startMinute = 18),
            train("I", "Pasila", "Ilmala", startMinute = 18),
        )
        val matches = rideMatches(rideBefore, longRide(startMinute = 23))
        assertEquals(listOf(question(rideBefore)), matches.with(chosen).questions)
    }

    @Test
    fun aTurnedDownTrainIsOnlyAskedAboutAgainWhenNoOtherTrainOfTheAnswersIsLeft() {
        val i = train("I", "Pasila", "Ilmala")
        val p = train("P", "Pasila", "Huopalahti")
        val withNewTrain = ride(i, train("T", "Pasila", "Kapyla"), p)
        val notSureAboutTOrP = answer(question(withNewTrain.answered(choseKNotI())), VehicleChoice.NotSure)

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
        val matches = rideMatches(clear, next)

        val answered = matches.with(answer(question(asked), VehicleChoice.NotSure)).answered

        assertEquals(listOf(clear, next), answered.rides)
    }

    @Test
    fun aTrainThatIsOnlyBehindNeedsNoAnswerUntilTheRideIsOver() {
        val behind = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila"), status = RideStatus.ONGOING)
        val elsewhere = ride(train("K", "Pasila", "Ilmala"), train("I", "Kapyla"), status = RideStatus.ONGOING)

        assertFalse(behind.needsAnswer())
        assertTrue(elsewhere.needsAnswer())
        assertTrue(behind.copy(status = RideStatus.PENDING).needsAnswer())
        assertTrue(behind.copy(status = RideStatus.VERIFIED).needsAnswer())
    }

    @Test
    fun aRideWithNothingSharedIsDroppedDuringTheJourneyAndTheOthersStay() {
        val sure = ride(train("U", "Kamppi", "Pasila"))
        val unsure = ride(train("K", "Kapyla", startMinute = 9), train("I", "Ilmala", startMinute = 9))
        val matches = rideMatches(sure, unsure)

        val answered = matches.with(answer(question(unsure), VehicleChoice.NotSure)).answered

        assertEquals(listOf(sure), answered.rides)
        assertEquals(listOf(RideRejectionReason.NOTHING_SHARED), answered.rejected.map { it.reason })
    }

    @Test
    fun aRideWithNothingSharedYetIsKeptUntilItIsOver() {
        val asked = ride(train("K", "Kapyla"), train("I", "Ilmala"), status = RideStatus.ONGOING)
        val notSure = answer(question(asked), VehicleChoice.NotSure)

        listOf(RideStatus.ONGOING, RideStatus.PENDING).forEach { status ->
            val kept = asked.copy(status = status).answered(notSure)
            assertEquals(status, kept.status)
            assertNull("no station counts yet", kept.sharedRide())
            assertTrue(kept.options.all { it.vehicle == null })
            assertEquals(TransitMode.COMMUTER_RAIL, kept.sharedMode)
            assertEquals(emptyList<VehicleQuestion>(), kept.questions())
        }

        val shared = ride(
            train("K", "Kapyla", "Huopalahti"),
            train("I", "Ilmala", "Huopalahti"),
            status = RideStatus.ONGOING,
        )
        assertEquals(setOf("Huopalahti"), shared.answered(notSure).options.single().transitLocationIds)

        val over = rideMatches(asked.copy(status = RideStatus.VERIFIED))
            .with(notSure).answered
        assertEquals(emptyList<MatchedRide>(), over.rides)
        assertEquals(listOf(RideRejectionReason.NOTHING_SHARED), over.rejected.map { it.reason })
    }

    @Test
    fun aSecondTapDoesNotAnswerTheQuestionAboutTheNextRide() {
        val first = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val next = ride(
            train("K", "Pasila", "Kapyla", startMinute = 8),
            train("I", "Pasila", "Ilmala", startMinute = 8),
        )
        val matches = rideMatches(first, next)
        val tapped = question(first).rideStartedAtEpochMillis

        listOf(VehicleChoice.NotSure, VehicleChoice.Vehicles(listOf(vehicleId("I")))).forEach { choice ->
            val firstTap = checkNotNull(matches.with().answerFor(tapped, choice))
            assertEquals(answer(question(first), choice), firstTap)

            assertNull(matches.with(firstTap).answerFor(tapped, choice))
            val aboutNext = matches.with(firstTap).answerFor(question(next).rideStartedAtEpochMillis, choice)
            assertEquals(answer(question(next), choice), aboutNext)
        }
    }

    @Test
    fun aSecondTapDoesNotAnswerTheNextRideWhenTheFirstOneWasDropped() {
        val first = ride(train("K", "Kapyla"), train("I", "Ilmala"))
        val next = ride(
            train("K", "Pasila", "Kapyla", startMinute = 8),
            train("I", "Pasila", "Ilmala", startMinute = 8),
        )
        val matches = rideMatches(first, next)
        val tapped = question(first).rideStartedAtEpochMillis

        val firstTap = checkNotNull(matches.with().answerFor(tapped, VehicleChoice.NotSure))

        assertEquals("nothing is shared", listOf(next), matches.with(firstTap).answered.rides)
        assertNull(matches.with(firstTap).answerFor(tapped, VehicleChoice.NotSure))
    }

    @Test
    fun aTapAnswersTheLastOfTwoRidesThatStartAtTheSameTime() {
        val first = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val last = ride(train("U", "Pasila", "Kapyla"), train("E", "Pasila", "Ilmala"))
        val matches = rideMatches(first, last)

        val tap = matches.with().answerFor(question(last).rideStartedAtEpochMillis, VehicleChoice.NotSure)

        assertEquals(answer(question(last), VehicleChoice.NotSure), tap)
    }

    @Test
    fun aTapStillAnswersItsQuestionWhenTheStartOfTheRideHasMoved() {
        val now = ride(
            train("K", "Pasila", "Kapyla", startMinute = 3),
            train("I", "Pasila", "Ilmala", startMinute = 3),
        )
        val undecided = now.alone().with()
        val choseK = VehicleChoice.Vehicles(listOf(vehicleId("K")))

        assertEquals(answer(question(now), choseK), undecided.answerFor(2 * 60_000L, choseK))
        assertNull(
            "that train is no longer possible",
            undecided.answerFor(2 * 60_000L, VehicleChoice.Vehicles(listOf(vehicleId("T")))),
        )
        assertNull("closer to the end of the ride", undecided.answerFor(4 * 60_000L, choseK))
    }

    @Test
    fun anUnansweredQuestionCountsAsNotSureOnlyInTheSettledRides() {
        val over = ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala"))
        val pending = ride(
            train("K", "Pasila", "Kapyla", startMinute = 30),
            train("I", "Pasila", "Ilmala", startMinute = 30),
            status = RideStatus.PENDING,
        )
        val nothingShared = ride(train("K", "Kapyla", startMinute = 60), train("I", "Ilmala", startMinute = 60))
        val matches = rideMatches(over, pending, nothingShared)

        val undecided = matches.with()

        assertEquals(matches, undecided.answered)
        assertEquals(listOf(question(over), question(nothingShared)), undecided.questions)
        val settled = undecided.settled()
        assertEquals(listOf(over.answered(answer(question(over), VehicleChoice.NotSure)), pending), settled.rides)
        assertEquals(listOf(RideRejectionReason.NOTHING_SHARED), settled.rejected.map { it.reason })
    }

    @Test
    fun aQuestionIsStillAboutItsRideWhenAVehicleIsLostAndTheStartMoves() {
        val asked = question(ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala")))
        fun isAboutRideFrom(startMinute: Int): Boolean {
            val now = ride(
                train("I", "Pasila", "Ilmala", startMinute = startMinute),
                train("T", "Pasila", "Kapyla", startMinute = startMinute),
            )
            return asked.isAbout(question(now), journeyOf(now))
        }

        assertTrue(isAboutRideFrom(startMinute = 10))
        assertFalse("too long after the question", isAboutRideFrom(startMinute = 11))
    }

    @Test
    fun aQuestionIsNotAboutTheNextRideOrAboutOtherVehicles() {
        val asked = question(ride(train("K", "Pasila", "Kapyla"), train("I", "Pasila", "Ilmala")))
        val changed = ride(train("K", "Pasila", "Kapyla"), train("T", "Pasila", "Ilmala"))
        val clear = ride(train("K", "Pasila", "Kapyla"))
        val next = ride(train("K", "Kapyla", "Pasila", startMinute = 8), train("I", "Kapyla", startMinute = 8))
        val other = ride(train("P", "Pasila", "Ilmala"), train("U", "Pasila", "Kapyla"))

        assertTrue(asked.isAbout(question(changed), journeyOf(changed, next)))
        assertFalse(asked.isAbout(question(next), journeyOf(changed, next)))
        assertFalse("it was about the ride that is clear now", asked.isAbout(question(next), journeyOf(clear, next)))
        assertFalse(asked.isAbout(question(other), journeyOf(other)))
        assertTrue("the vehicles decide", asked.isAbout(question(changed), journeyOf(other, changed)))
    }

    @Test
    fun aQuestionLooksTheSameWhileItHasTheSameChoicesForTheSameRide() {
        val k = train("K", "Pasila", "Kapyla")
        val alongside = train("T", "Pasila", "Kapyla")
        val i = train("I", "Pasila", "Ilmala")
        val shown = question(ride(k, alongside, i))
        val otherMatchFirst = question(ride(i, alongside, k))

        assertTrue(shown.looksLike(otherMatchFirst))
        assertEquals(shown.choices().map(VehicleOption::id), otherMatchFirst.choices().map(VehicleOption::id))
        assertFalse("one vehicle less", shown.looksLike(question(ride(k, i))))
        assertFalse(
            "the same vehicles in other choices",
            shown.looksLike(question(ride(k, train("T", "Pasila", "Ilmala"), i))),
        )
        val wayBack = ride(
            train("K", "Pasila", "Kapyla", startMinute = 30),
            train("T", "Pasila", "Kapyla", startMinute = 30),
            train("I", "Pasila", "Ilmala", startMinute = 30),
        )
        assertFalse("another ride", shown.looksLike(question(wayBack)))
    }

    private fun journeyOf(vararg rides: MatchedRide) = OngoingJourney(
        id = "journey",
        startedAtEpochMillis = 0L,
        phase = OngoingJourneyPhase.Tracking(),
        rides = rides.toList(),
    )

    /** Picks the choice that has the train [route] behind it. */
    private fun chose(route: String, question: VehicleQuestion): VehicleAnswer =
        answer(question, question.choices().single { vehicleId(route) in it.id }.choice)

    private fun answer(question: VehicleQuestion, choice: VehicleChoice): VehicleAnswer =
        checkNotNull(question.ride.alone().with().answerFor(question.rideStartedAtEpochMillis, choice))

    private fun question(ride: MatchedRide): VehicleQuestion = ride.questions().single()

    private fun MatchedRide.questions(): List<VehicleQuestion> = alone().with().questions

    private fun MatchedRide.alone() = rideMatches(this)

    private fun RideMatches.with(vararg answers: VehicleAnswer) = UndecidedRides(this, answers.toList())

    private fun MatchedRide.answered(vararg answers: VehicleAnswer): MatchedRide {
        val answered = alone().with(*answers).answered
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
