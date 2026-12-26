package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicleId
import kotlinx.coroutines.flow.StateFlow

/** The one **Ongoing Journey**. It is saved as it happens and survives the app being closed. */
interface OngoingJourneyRepository {
    val state: StateFlow<OngoingJourneyState>

    /**
     * Starts an **Ongoing Journey**, or does nothing while one is not over yet. Something must then
     * call [OngoingJourneyTracker.run] for it to be tracked.
     */
    suspend fun start(): Result<Unit>

    /** Ends tracking. The **Rides** are verified next. */
    suspend fun finish()

    /** @param vehicleId null for "Not sure", which keeps only the **Stops** all options share. */
    suspend fun answer(question: VehicleQuestion, vehicleId: LiveVehicleId?)

    /** Deletes the **Ongoing Journey** once the player has seen how it ended. */
    suspend fun dismiss()
}
