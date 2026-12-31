package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.testing.fixtures.sampleAskingPhase
import com.proj.hslnav.core.testing.fixtures.sampleJourneyWithQuestions
import com.proj.hslnav.core.testing.fixtures.sampleTramRide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L

class OngoingJourneyAlertPolicyTest {
    private val policy = OngoingJourneyAlertPolicy()
    private val tram4 = sampleTramRide("4", "A", "B")
    private val tram7 = sampleTramRide("7", "A", "C")
    private val tram10 = sampleTramRide("10", "A", "C")

    @Test
    fun aQuestionThatChangesIsShownAgainWithoutSound() {
        // Without tram 10, the ride starts a little later.
        val early = sampleTramRide("10", "A", "C", startedAtEpochMillis = -5_000L)
        assertFalse(ask(listOf(tram4, early)).isSilent())

        val changed = listOf(sampleTramRide("4", "A", "B", "D"), sampleTramRide("7", "A", "B", "E"))
        assertTrue(ask(changed).isSilent())

        assertEquals(AlertChange.Clear, ask())
        assertFalse("the question before was answered", ask(changed).isSilent())
    }

    @Test
    fun aQuestionThatLooksTheSameIsNotShownAgain() {
        ask(listOf(tram4, tram10))

        assertEquals("another best match", AlertChange.Keep, ask(listOf(tram10, tram4)))
    }

    @Test
    fun aQuestionAboutOtherVehiclesMakesASound() {
        ask(listOf(tram4, tram10))

        assertTrue(ask(listOf(sampleTramRide("1", "C", "D"), sampleTramRide("3", "C", "E"))).makesSound())
    }

    @Test
    fun theNextRideIsAskedAboutWhileTheQuestionBeforeIsOpen() {
        val first = listOf(tram4, tram10)
        val wayBack = wayBack(startedAtEpochMillis = 10 * MINUTE)
        ask(first)

        assertTrue(ask(first, wayBack).makesSound())
        assertTrue("already asked", ask(first).isSilent())
    }

    @Test
    fun theNextRideWithTheSameVehiclesMakesASoundWhenTheRideBeforeHasBecomeClear() {
        ask(listOf(tram4, tram10))

        val soonAfter = sampleJourneyWithQuestions(
            undecided = listOf(wayBack(startedAtEpochMillis = 5 * MINUTE)),
            decided = listOf(tram4),
        )
        assertTrue(questionFor(soonAfter).makesSound())
    }

    @Test
    fun aRideThatStartsMoreThanTenMinutesLaterIsAnotherOne() {
        ask(listOf(tram4, tram10))
        assertTrue(ask(wayBack(startedAtEpochMillis = 10 * MINUTE)).isSilent())

        assertTrue(ask(wayBack(startedAtEpochMillis = 20 * MINUTE + 1)).makesSound())
    }

    @Test
    fun theLastTimeBeforeTheRevealMakesASoundOnce() {
        val rides = listOf(tram4, tram10)
        ask(rides)

        assertEquals(AlertChange.Keep, ask(rides, phase = ::verifying))
        assertTrue(ask(rides, phase = ::sampleAskingPhase).makesSound())
        assertTrue(ask(listOf(tram4, tram7), phase = ::sampleAskingPhase).isSilent())
    }

    @Test
    fun afterAndroidClosedTheApp_onlyTheLastTimeMakesASoundAgain() {
        fun soundsAgainAfterRestart(
            phase: (List<VehicleQuestion>) -> OngoingJourneyPhase,
            isLastTimeOnScreen: Boolean,
        ): Boolean {
            val journey = sampleJourneyWithQuestions(listOf(listOf(tram4, tram10)), phase)
            val question = questionFor(journey, OngoingJourneyAlertPolicy(), isLastTimeOnScreen)
            assertFalse("Android decides, because it knows if a question is on the screen", question.isSilent())
            return question.makesSound()
        }

        assertFalse(soundsAgainAfterRestart(::verifying, isLastTimeOnScreen = false))
        assertTrue(soundsAgainAfterRestart(::sampleAskingPhase, isLastTimeOnScreen = false))
        assertFalse(soundsAgainAfterRestart(::sampleAskingPhase, isLastTimeOnScreen = true))
    }

    @Test
    fun thereAreNoAlertsWhileTheAppIsOnScreen() {
        val asking = sampleJourneyWithQuestions(listOf(listOf(tram4, tram10)), ::sampleAskingPhase)
        val cleared = AlertChanges(question = AlertChange.Clear, reveal = AlertChange.Clear)
        questionFor(asking)

        assertEquals(cleared, policy.alertsFor(asking, isInForeground = true) { false })
        assertTrue("the player left without an answer", questionFor(asking).makesSound())
        assertEquals(cleared, policy.alertsFor(journey = null, isInForeground = false) { false })
    }

    @Test
    fun theRevealIsShownOnce() {
        val ended = sampleJourneyWithQuestions(emptyList(), { OngoingJourneyPhase.Ended.Accepted(60_000L, "1") })
        fun reveal(journey: OngoingJourney) = policy.alertsFor(journey, isInForeground = false) { false }.reveal

        assertEquals(AlertChange.Clear, reveal(ended.copy(phase = verifying(emptyList()))))
        assertEquals(AlertChange.Show(ended), reveal(ended))
        assertEquals(AlertChange.Keep, reveal(ended))
        val next = ended.copy(id = "next", phase = OngoingJourneyPhase.Ended.Accepted(60_000L, "2"))
        assertEquals(AlertChange.Show(next), reveal(next))
    }

    @Test
    fun theOngoingNotificationChangesOnlyWhenItLooksDifferent() {
        val journey = sampleJourneyWithQuestions(listOf(listOf(tram4, tram10)))

        assertTrue(policy.shouldUpdateOngoing(journey))
        assertFalse(policy.shouldUpdateOngoing(journey.copy(phase = OngoingJourneyPhase.Tracking())))
        assertTrue(policy.shouldUpdateOngoing(journey.copy(phase = verifying(emptyList()))))
    }

    private fun verifying(questions: List<VehicleQuestion>) = OngoingJourneyPhase.Verifying(60_000L, questions)

    /** The same trams in the other direction. */
    private fun wayBack(startedAtEpochMillis: Long) = listOf(
        sampleTramRide("4", "B", "A", startedAtEpochMillis = startedAtEpochMillis),
        sampleTramRide("10", "B", "C", startedAtEpochMillis = startedAtEpochMillis),
    )

    /** @param rides one list for each ride with a question. */
    private fun ask(
        vararg rides: List<Ride>,
        phase: (List<VehicleQuestion>) -> OngoingJourneyPhase = OngoingJourneyPhase::Tracking,
    ) =
        questionFor(sampleJourneyWithQuestions(rides.toList(), phase))

    private fun questionFor(
        journey: OngoingJourney,
        policy: OngoingJourneyAlertPolicy = this.policy,
        isLastTimeOnScreen: Boolean = false,
    ): AlertChange<QuestionAlert> = policy.alertsFor(journey, isInForeground = false) { isLastTimeOnScreen }.question

    private fun AlertChange<QuestionAlert>.isSilent(): Boolean = (this as AlertChange.Show).alert.isSilent

    /** Also while a question is still on the screen. */
    private fun AlertChange<QuestionAlert>.makesSound(): Boolean =
        !isSilent() && !(this as AlertChange.Show).alert.onlyAlertOnce
}
