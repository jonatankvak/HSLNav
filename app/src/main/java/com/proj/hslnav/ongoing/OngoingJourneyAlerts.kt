package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourney

/**
 * Shows what [OngoingJourneyAlertPolicy] decides. The app's hosts call from different threads, so one
 * lock keeps what is remembered and what is on the screen the same.
 *
 * @param currentJourney read only inside the lock. Otherwise a host that had to wait for it could bring
 * back what another one just replaced.
 */
internal class OngoingJourneyAlerts(
    private val platform: OngoingJourneyPlatform,
    private val currentJourney: () -> OngoingJourney?,
) {
    private val lock = Any()
    private val policy = OngoingJourneyAlertPolicy()
    private var isInForeground = false

    fun setInForeground(value: Boolean) = synchronized(lock) {
        isInForeground = value
        sync()
    }

    /** Remembers the journey as shown, unless [show] throws. */
    fun showInitialNotification(show: (OngoingJourney?) -> Unit) = synchronized(lock) {
        val journey = currentJourney()
        show(journey)
        policy.onOngoingShown(journey)
    }

    fun updateOngoing() = synchronized(lock) {
        val journey = currentJourney()
        if (journey != null && policy.shouldUpdateOngoing(journey)) {
            platform.showOngoing(journey)
            policy.onOngoingShown(journey)
        }
    }

    fun sync() = synchronized(lock) {
        val changes = policy.alertsFor(currentJourney(), isInForeground, platform::isLastTimeQuestionOnScreen)
        carryOut(OngoingJourneyAlert.QUESTION, changes.question, platform::showQuestion)
        carryOut(OngoingJourneyAlert.REVEAL, changes.reveal, platform::showReveal)
    }

    private fun <T> carryOut(alert: OngoingJourneyAlert, change: AlertChange<T>, show: (T) -> Unit) = when (change) {
        AlertChange.Keep -> Unit
        AlertChange.Clear -> platform.clear(alert)
        is AlertChange.Show -> show(change.alert)
    }
}
