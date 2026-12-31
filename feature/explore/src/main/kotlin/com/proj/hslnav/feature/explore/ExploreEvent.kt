package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.model.TransitMode

/** Everything the player can ask for on Explore. The nested types say who handles it. */
sealed interface ExploreEvent {
    /** Handled by [ExploreViewModel]. */
    sealed interface Action : ExploreEvent

    /** Handled by [rememberExploreLocationAccess], because it may need a system dialog or the Settings app. */
    sealed interface LocationRequest : ExploreEvent

    data class SelectModeFilter(val mode: TransitMode?) : Action

    data class SelectStop(val stopId: String?) : Action

    data object RecenterMap : Action

    data object Retry : Action

    data object FinishJourney : Action

    data class AnswerVehicleQuestion(val question: VehicleQuestion, val choice: VehicleChoice) : Action

    data object DismissEndedJourney : Action

    data object DismissStartNotice : Action

    /** Starts an **Ongoing Journey** once precise location is allowed. */
    data object StartJourney : LocationRequest

    /** Asks for any location access, to browse the map around the player. */
    data object AllowLocation : LocationRequest

    /** Asks for precise location while an **Ongoing Journey** is already running. */
    data object AllowPreciseLocation : LocationRequest

    data object TurnOnLocation : LocationRequest

    data object OpenProfile : ExploreEvent
}
