package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyStatusCopy
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.statusCopy
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide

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
 * remembers what was shown until Android closes the app. The app's hosts call from different threads,
 * so one lock keeps what is remembered and what is on the screen the same.
 *
 * @param currentJourney read only inside the lock. Otherwise a host that had to wait for it could bring
 * back what another one just replaced.
 */
internal class OngoingJourneyAlerts(
    private val platform: OngoingJourneyPlatform,
    private val currentJourney: () -> OngoingJourney?,
) {
    private val lock = Any()
    private var isInForeground = false
    private var shownOngoing: OngoingSnapshot? = null
    private var asked: AskedQuestions? = null

    /** An ended journey never changes its result. */
    private var shownRevealId: String? = null

    fun setInForeground(value: Boolean) = synchronized(lock) {
        isInForeground = value
        sync()
    }

    /**
     * Remembers the journey as shown, unless [show] throws.
     *
     * @param show gets null when the journey is not loaded yet.
     */
    fun showInitialNotification(show: (OngoingJourney?) -> Unit) = synchronized(lock) {
        val journey = currentJourney()
        show(journey)
        shownOngoing = journey?.let(::OngoingSnapshot)
    }

    /** Skips a notification that already shows the same, because Android limits how often it may change. */
    fun updateOngoing() = synchronized(lock) {
        val journey = currentJourney()
        val snapshot = journey?.let(::OngoingSnapshot)
        if (journey != null && snapshot != shownOngoing) {
            platform.showOngoing(journey)
            shownOngoing = snapshot
        }
    }

    /** Only a journey that is still tracking can be paused. The next [sync] with the app on screen clears it. */
    fun showPaused() = synchronized(lock) {
        if (currentJourney()?.phase is OngoingJourneyPhase.Tracking) platform.showPaused()
    }

    /**
     * There are no alerts while the app is on screen, because Explore shows the banner or opens the
     * reveal directly. That also forgets what was shown, so a player who leaves without an answer is
     * asked again with a sound.
     */
    fun sync() = synchronized(lock) {
        if (isInForeground) platform.clear(OngoingJourneyAlert.PAUSED)
        val journey = currentJourney().takeUnless { isInForeground }
        syncQuestion(journey)
        syncReveal(journey)
    }

    /** Makes a sound for every ride with a question, and once more before the reveal. */
    private fun syncQuestion(journey: OngoingJourney?) {
        val before = asked
        val now = journey?.takeIf { it.questions.isNotEmpty() }?.let {
            AskedQuestions(it.questions, isLastTime = it.phase is OngoingJourneyPhase.Asking)
        }
        asked = now
        when {
            now == null -> platform.clear(OngoingJourneyAlert.QUESTION)
            // After Android closed the app, only the question on the screen tells what was asked before.
            before == null -> platform.showQuestion(
                now.toAlert(isSilent = false, onlyAlertOnce = now.isLastTime == platform.isLastTimeQuestionOnScreen()),
            )
            !before.looksLike(now) -> platform.showQuestion(
                now.toAlert(isSilent = before.includesShownOf(now, journey.rides), onlyAlertOnce = false),
            )
        }
    }

    private fun syncReveal(journey: OngoingJourney?) {
        val ended = journey?.takeIf { it.phase is OngoingJourneyPhase.Ended }
        val before = shownRevealId
        shownRevealId = ended?.id
        when {
            ended == null -> platform.clear(OngoingJourneyAlert.REVEAL)
            ended.id != before -> platform.showReveal(ended)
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
