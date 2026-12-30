package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride

sealed interface OngoingJourneyState {
    /** The saved **Ongoing Journey** is still being read. */
    data object Loading : OngoingJourneyState

    data object None : OngoingJourneyState

    data class Active(val journey: OngoingJourney) : OngoingJourneyState
}

val OngoingJourneyState.journeyOrNull: OngoingJourney?
    get() = (this as? OngoingJourneyState.Active)?.journey

enum class OngoingJourneyPhase {
    TRACKING,

    /** Finished, and its **Rides** are being checked. A **Pending Ride** waits here for the internet. */
    VERIFYING,

    /** Finished, but [OngoingJourney.questions] should be answered before the reveal. */
    ASKING,

    /** Over. The player has not seen the result yet. */
    ENDED,
}

/**
 * The **Ongoing Journey** as it is known right now.
 *
 * @property finishedAtEpochMillis null while [phase] is [OngoingJourneyPhase.TRACKING].
 * @property rides in travel order. Answered questions leave only the chosen vehicle.
 * @property questions in travel order, see [activeQuestion].
 * @property currentVehicle the vehicle the player is on, as it was last seen. Null after "Not sure".
 * @property isOffline true while **Live Vehicles** cannot be seen.
 * @property acceptedJourneyId set when it ended as a **Journey**. Null in
 * [OngoingJourneyPhase.ENDED] means that no **Ride** was verified.
 */
data class OngoingJourney(
    val id: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long?,
    val phase: OngoingJourneyPhase,
    val path: List<JourneyPathPoint> = emptyList(),
    val rides: List<MatchedRide> = emptyList(),
    val rejected: List<RejectedRide> = emptyList(),
    val currentVehicle: LiveVehicle? = null,
    val questions: List<VehicleQuestion> = emptyList(),
    val isOffline: Boolean = false,
    val location: PlayerLocationStatus = PlayerLocationStatus.LOCATING,
    val acceptedJourneyId: String? = null,
) {
    /** The one to ask now. The latest ride comes first, because that is the one the player has in mind. */
    val activeQuestion: VehicleQuestion? get() = questions.lastOrNull().takeIf { phase != OngoingJourneyPhase.ENDED }
}

enum class PlayerLocationStatus {
    LOCATING,
    AVAILABLE,

    /** Only approximate location is allowed, which is too coarse to match a vehicle. */
    APPROXIMATE_ONLY,
    PERMISSION_REQUIRED,
    TURNED_OFF,
}

/** Asks which vehicle the player was on, because the answer changes which **Transit Locations** count. */
data class VehicleQuestion(val ride: MatchedRide) {
    init {
        require(ride.options.all { it.vehicle != null }) {
            "VehicleQuestion requires a vehicle on every option"
        }
    }

    val rideStartedAtEpochMillis: Long = ride.startedAtEpochMillis

    /** One for each choice: the best match of the vehicles behind it. [optionsToShow] has the order for the screen. */
    val options: List<Ride> = ride.choices

    /** Every ride behind the choice [option]. They count the same **Transit Locations**. */
    fun ridesOf(option: Ride): List<Ride> = ride.options.filter { it.transitLocationIds == option.transitLocationIds }

    /** What to answer when the player picks [option]. */
    fun choiceOf(option: Ride): VehicleChoice.Vehicles =
        VehicleChoice.Vehicles(ridesOf(option).mapNotNull { it.vehicle?.id })
}
