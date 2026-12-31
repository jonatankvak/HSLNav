package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyStatusCopy
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.statusCopy
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide

/** What to do with a notification that may already be on the screen. */
internal sealed interface AlertChange<out T> {
    data object Keep : AlertChange<Nothing>

    data object Clear : AlertChange<Nothing>

    data class Show<T>(val alert: T) : AlertChange<T>
}

internal data class AlertChanges(
    val question: AlertChange<QuestionAlert>,
    val reveal: AlertChange<OngoingJourney>,
)

/**
 * @property isLastTime true when the journey waits for the answer.
 * @property isSilent true when the player was already asked about this ride.
 * @property onlyAlertOnce true when it makes a sound only if no question is on the screen.
 */
data class QuestionAlert(
    val question: VehicleQuestion,
    val isLastTime: Boolean,
    val isSilent: Boolean,
    val onlyAlertOnce: Boolean,
)

/**
 * Decides which notifications of the **Ongoing Journey** change, and which of them make a sound. It
 * remembers what was shown until Android closes the app. Not thread-safe.
 */
internal class OngoingJourneyAlertPolicy {
    private var shownOngoing: OngoingSnapshot? = null
    private var asked: AskedQuestions? = null

    /** An ended journey never changes its result. */
    private var shownRevealId: String? = null

    /** False when the notification already shows the same, because Android limits how often it may change. */
    fun shouldUpdateOngoing(journey: OngoingJourney): Boolean = OngoingSnapshot(journey) != shownOngoing

    /** @param journey null when the notification was shown before the journey was loaded. */
    fun onOngoingShown(journey: OngoingJourney?) {
        shownOngoing = journey?.let(::OngoingSnapshot)
    }

    /**
     * There are no alerts while the app is on screen, because Explore shows the banner or opens the
     * reveal directly. That also forgets what was shown, so a player who leaves without an answer is
     * asked again with a sound.
     *
     * @param isLastTimeOnScreen whether the question on the screen is one with [QuestionAlert.isLastTime].
     * After Android closed the app, only that tells what was asked before.
     */
    fun alertsFor(
        journey: OngoingJourney?,
        isInForeground: Boolean,
        isLastTimeOnScreen: () -> Boolean,
    ): AlertChanges {
        val shown = journey.takeUnless { isInForeground }
        return AlertChanges(question = questionFor(shown, isLastTimeOnScreen), reveal = revealFor(shown))
    }

    /** Makes a sound for every ride with a question, and once more before the reveal. */
    private fun questionFor(journey: OngoingJourney?, isLastTimeOnScreen: () -> Boolean): AlertChange<QuestionAlert> {
        val before = asked
        val now = journey?.takeIf { it.questions.isNotEmpty() }?.let {
            AskedQuestions(it.questions, isLastTime = it.phase is OngoingJourneyPhase.Asking)
        }
        asked = now
        return when {
            now == null -> AlertChange.Clear
            before == null -> AlertChange.Show(
                now.toAlert(isSilent = false, onlyAlertOnce = now.isLastTime == isLastTimeOnScreen()),
            )
            before.looksLike(now) -> AlertChange.Keep
            else -> AlertChange.Show(
                now.toAlert(isSilent = before.includesShownOf(now, journey.rides), onlyAlertOnce = false),
            )
        }
    }

    private fun revealFor(journey: OngoingJourney?): AlertChange<OngoingJourney> {
        val ended = journey?.takeIf { it.phase is OngoingJourneyPhase.Ended }
        val before = shownRevealId
        shownRevealId = ended?.id
        return when {
            ended == null -> AlertChange.Clear
            ended.id == before -> AlertChange.Keep
            else -> AlertChange.Show(ended)
        }
    }
}

/** Everything the ongoing notification shows. Only while tracking it has a clock and a Finish button. */
private data class OngoingSnapshot(
    val status: OngoingJourneyStatusCopy,
    val isTracking: Boolean,
    val startedAtEpochMillis: Long,
) {
    constructor(journey: OngoingJourney) : this(
        status = journey.statusCopy(),
        isTracking = journey.phase is OngoingJourneyPhase.Tracking,
        startedAtEpochMillis = journey.startedAtEpochMillis,
    )
}

/** Every open question of the journey. The last one is shown. */
private class AskedQuestions(
    private val questions: List<VehicleQuestion>,
    val isLastTime: Boolean,
) {
    private val shown: VehicleQuestion = questions.last()

    fun looksLike(other: AskedQuestions): Boolean = isLastTime == other.isLastTime &&
        shown.rideStartedAtEpochMillis == other.shown.rideStartedAtEpochMillis &&
        shown.vehiclesByChoice() == other.shown.vehiclesByChoice()

    /** True when the player was already asked about the ride that [later] shows. */
    fun includesShownOf(later: AskedQuestions, laterRides: List<MatchedRide>): Boolean =
        isLastTime == later.isLastTime && questions.any { it.isAbout(later.shown.ride, laterRides) }

    fun toAlert(isSilent: Boolean, onlyAlertOnce: Boolean) = QuestionAlert(shown, isLastTime, isSilent, onlyAlertOnce)

    /** Without their order, so that the buttons do not swap while the player reaches for one. */
    private fun VehicleQuestion.vehiclesByChoice(): Set<Set<LiveVehicleId>> =
        options.map { choiceOf(it).vehicleIds.toSet() }.toSet()
}
