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

    /** @param vehicleIds every vehicle behind the button, or none for "Not sure". */
    suspend fun answer(rideStartedAtEpochMillis: Long, vehicleIds: List<LiveVehicleId>) {
        repository.answer(rideStartedAtEpochMillis, vehicleIds)
        showResult()
    }

    private fun showResult() {
        val journey = repository.state.value.journeyOrNull
        verificationWork.sync(journey)
        notifications.syncAlerts(journey, foregroundState.isInForeground)
    }
}
