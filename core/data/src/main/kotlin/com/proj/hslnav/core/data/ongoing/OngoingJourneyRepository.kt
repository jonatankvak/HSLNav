package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicleId
import kotlinx.coroutines.flow.StateFlow

/** The one **Ongoing Journey**. It is saved as it happens and survives the app being closed. */
interface OngoingJourneyRepository {
    /**
     * Current state of the **Ongoing Journey**. Transitions out of [OngoingJourneyState.Loading]
     * automatically on first observation or command.
     */
    val state: StateFlow<OngoingJourneyState>

    /**
     * Starts an **Ongoing Journey**, or does nothing while one is not over yet. Call [run] from a
     * foreground host to record locations and match **Rides**.
     */
    suspend fun start(): Result<Unit>

    /** Ends tracking, or does nothing when it is already over. The **Rides** are verified next. */
    suspend fun finish()

    /**
     * Records the player's answer for an **Undecided Ride** identified by [rideStartedAtEpochMillis].
     * Recomputes pending questions locally from the **Durable Store** if needed after process death.
     *
     * @param vehicleIds every vehicle behind the player's choice ([VehicleQuestion.vehicleIdsOf]), or
     * none for "Not sure", which keeps only what all options share.
     */
    suspend fun answer(rideStartedAtEpochMillis: Long, vehicleIds: List<LiveVehicleId>)

    /** Deletes the **Ongoing Journey** once the player has seen how it ended, and does nothing before that. */
    suspend fun dismiss()

    /**
     * Records the **Ongoing Journey** while it is tracking, and then verifies it. Returns once it
     * has ended, needs an answer from the player, or needs the internet. Returns at once when it is
     * already running.
     */
    suspend fun run()

    /** Like [run], but never records anything, so it needs no foreground host. */
    suspend fun verify()
}
