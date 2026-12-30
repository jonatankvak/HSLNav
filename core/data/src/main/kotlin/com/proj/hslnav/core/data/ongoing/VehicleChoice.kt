package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicleId

/** What the player answers to a [VehicleQuestion]. */
sealed interface VehicleChoice {
    /** None for [NotSure]. */
    val vehicleIds: List<LiveVehicleId>

    /** Keeps only the **Transit Locations** that all the vehicles share. */
    data object NotSure : VehicleChoice {
        override val vehicleIds: List<LiveVehicleId> = emptyList()
    }

    /** One of these vehicles. They serve the same **Transit Locations**, see [VehicleQuestion.choiceOf]. */
    data class Vehicles(override val vehicleIds: List<LiveVehicleId>) : VehicleChoice {
        init {
            require(vehicleIds.isNotEmpty()) { "Without a vehicle the answer is NotSure." }
        }
    }
}
