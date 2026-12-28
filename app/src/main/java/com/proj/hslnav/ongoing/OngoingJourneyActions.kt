package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyTracker
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.model.LiveVehicleId
import javax.inject.Inject

/** What the notification buttons do. They also work after Android has closed the app. */
class OngoingJourneyActions @Inject constructor(
    private val tracker: OngoingJourneyTracker,
    private val repository: OngoingJourneyRepository,
    private val notifications: OngoingJourneyNotifications,
    private val verificationWork: JourneyVerificationWork,
    private val foregroundState: AppForegroundState,
) {
    suspend fun finish() {
        repository.finish()
        showResult()
        // Does nothing while the service runs, because Android keeps the notification of the service.
        notifications.clearOngoing()
    }

    /** @param vehicleId null for "Not sure". */
    suspend fun answer(rideStartedAtEpochMillis: Long, vehicleId: LiveVehicleId?) {
        tracker.load()
        // Questions are not saved, so after a restart of the app they have to be found again.
        val question = question(rideStartedAtEpochMillis) ?: run {
            tracker.refreshLocalQuestions()
            question(rideStartedAtEpochMillis)
        }
        if (question != null) repository.answer(question, vehicleId)
        showResult()
    }

    private fun question(rideStartedAtEpochMillis: Long): VehicleQuestion? =
        repository.state.value.journeyOrNull?.questions
            ?.firstOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }

    private fun showResult() {
        val journey = repository.state.value.journeyOrNull
        verificationWork.sync(journey)
        notifications.syncAlerts(journey, foregroundState.isInForeground)
    }
}
