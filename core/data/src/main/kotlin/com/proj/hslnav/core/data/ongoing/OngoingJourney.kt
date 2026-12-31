package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.MatchedRide

sealed interface OngoingJourneyState {
    /** The saved **Ongoing Journey** is still being read. */
    data object Loading : OngoingJourneyState

    data object None : OngoingJourneyState

    data class Active(val journey: OngoingJourney) : OngoingJourneyState
}

val OngoingJourneyState.journeyOrNull: OngoingJourney?
    get() = (this as? OngoingJourneyState.Active)?.journey

/**
 * The **Ongoing Journey** as it is known right now.
 *
 * @property rides in travel order. Answered questions leave only the chosen vehicle.
 * @property currentVehicle the vehicle the player is on, as it was last seen. Null after "Not sure".
 * @property isOffline true while **Live Vehicles** cannot be seen.
 */
data class OngoingJourney(
    val id: String,
    val startedAtEpochMillis: Long,
    val phase: OngoingJourneyPhase,
    val path: List<JourneyPathPoint> = emptyList(),
    val rides: List<MatchedRide> = emptyList(),
    val currentVehicle: LiveVehicle? = null,
    val isOffline: Boolean = false,
    val location: PlayerLocationStatus = PlayerLocationStatus.LOCATING,
) {
    /** The open ones in travel order. */
    val questions: List<VehicleQuestion> get() = phase.questions

    /** The one to ask now. The latest ride comes first, because that is the one the player has in mind. */
    val activeQuestion: VehicleQuestion? get() = questions.lastOrNull()
}

enum class PlayerLocationStatus {
    LOCATING,
    AVAILABLE,

    /** Only approximate location is allowed, which is too coarse to match a vehicle. */
    APPROXIMATE_ONLY,
    PERMISSION_REQUIRED,
    TURNED_OFF,
}
