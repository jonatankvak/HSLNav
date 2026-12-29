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
    }

    /** @param vehicleIds every vehicle behind the button, or none for "Not sure". */
    suspend fun answer(rideStartedAtEpochMillis: Long, vehicleIds: List<LiveVehicleId>) {
        tracker.load()
        // Questions are not saved, so after a restart of the app they have to be found again.
        val question = question(rideStartedAtEpochMillis) ?: run {
            tracker.refreshLocalQuestions()
            question(rideStartedAtEpochMillis)
        }
        if (question != null) repository.answer(question, vehicleIds)
        showResult()
    }

    private fun question(rideStartedAtEpochMillis: Long): VehicleQuestion? =
        repository.state.value.journeyOrNull?.questions
            // The last one, like the notification, in case two rides start at the same time.
            ?.lastOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }

    private fun showResult() {
        val journey = repository.state.value.journeyOrNull
        verificationWork.sync(journey)
        notifications.syncAlerts(journey, foregroundState.isInForeground)
    }
}
