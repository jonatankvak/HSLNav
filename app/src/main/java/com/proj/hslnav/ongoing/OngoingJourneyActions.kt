package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.model.LiveVehicleId
import javax.inject.Inject

/** What the notification buttons do. They also work after Android has closed the app. */
class OngoingJourneyActions @Inject constructor(
    private val repository: OngoingJourneyRepository,
    private val notifications: OngoingJourneyNotifications,
    private val verificationWork: JourneyVerificationWork,
    private val foregroundState: AppForegroundState,
) {
    suspend fun finish() {
        repository.finish()
        showResult()
    }

    /** @param vehicleId null for "Not sure". */
    suspend fun answer(rideStartedAtEpochMillis: Long, vehicleId: LiveVehicleId?) {
        repository.answer(rideStartedAtEpochMillis, vehicleId)
        showResult()
    }

    private fun showResult() {
        val journey = repository.state.value.journeyOrNull
        verificationWork.sync(journey)
        notifications.syncAlerts(journey, foregroundState.isInForeground)
    }
}
