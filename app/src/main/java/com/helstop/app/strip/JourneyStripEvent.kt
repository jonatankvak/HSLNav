package com.helstop.app.strip

import com.helstop.core.data.ongoing.VehicleChoice
import com.helstop.core.data.ongoing.VehicleQuestion

/** Everything the player can ask for in the Journey Strip. The nested type says what the app shell handles. */
sealed interface JourneyStripEvent {
    /** Handled by [JourneyStripViewModel]. */
    sealed interface Action : JourneyStripEvent

    data object Expand : Action

    data object Collapse : Action

    /** Asks first when the ride would not count. */
    data object Finish : Action

    data object FinishAnyway : Action

    data class Answer(val question: VehicleQuestion, val choice: VehicleChoice) : Action

    /** The player has seen why nothing counted. */
    data object Dismiss : Action

    data object AllowPreciseLocation : JourneyStripEvent

    data object TurnOnLocation : JourneyStripEvent

    /** The rewards, and the path of a journey that did not count, are on the map. */
    data object OpenExplore : JourneyStripEvent
}
