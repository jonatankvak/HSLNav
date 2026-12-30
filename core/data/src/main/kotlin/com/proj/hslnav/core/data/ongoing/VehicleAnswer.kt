package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.VehicleAnswer

internal fun VehicleAnswer(question: VehicleQuestion, choice: VehicleChoice): VehicleAnswer = VehicleAnswer(
    rideStartedAtEpochMillis = question.rideStartedAtEpochMillis,
    offered = question.options.map { question.choiceOf(it).vehicleIds },
    chosen = choice.vehicleIds,
)

/** It is saved without any chosen vehicle. */
private val VehicleAnswer.isNotSure: Boolean get() = chosen.isEmpty()

/** The vehicles of the other choices. "Not sure" turns down none. */
internal val VehicleAnswer.turnedDown: List<LiveVehicleId>
    get() = if (isNotSure) emptyList() else offered.flatten().filterNot(chosen::contains)

internal fun VehicleAnswer.isAbout(ride: MatchedRide, rides: List<MatchedRide>): Boolean =
    rides.askedAbout(rideStartedAtEpochMillis, asked = offered.flatten().toSet()) == ride

/** The rides of the chosen vehicles that are still possible. */
private fun VehicleAnswer.chosenIn(ride: MatchedRide): List<Ride> = ride.options.filter { it.vehicle?.id in chosen }

/** Null for "Not sure", and when one of the chosen vehicles is no longer possible. */
internal fun VehicleAnswer.allChosenIn(ride: MatchedRide): List<Ride>? =
    chosenIn(ride).takeIf { !isNotSure && it.size == chosen.size }

/**
 * False when the player now has something else to choose from. An answer still counts when the
 * vehicles turn out to serve the same **Transit Locations**, because it also decides the route.
 */
internal fun VehicleAnswer.stillAnswers(ride: MatchedRide): Boolean =
    if (isNotSure) leavesUnsure(ride) else chosenIn(ride).isNotEmpty()

/**
 * Leaves only the chosen vehicles, or for "Not sure" what the vehicles share. When the vehicles
 * went different ways after the answer, only the player can tell which of them it was.
 */
internal fun VehicleAnswer.applyTo(ride: MatchedRide): MatchedRide? = when {
    isNotSure -> ride.whenNotSure()
    ride.needsAnswer() -> ride
    else -> ride.copy(options = chosenIn(ride))
}

/** "Not sure" means nothing once only one of the choices is left. */
private fun VehicleAnswer.leavesUnsure(ride: MatchedRide): Boolean {
    val stillPossible = offered.mapNotNull { ids ->
        ids.firstNotNullOfOrNull { id -> ride.options.find { it.vehicle?.id == id } }
    }
    val isOver = ride.status != RideStatus.ONGOING
    fun wasOffered(choice: Ride) = stillPossible.any {
        if (isOver) it.transitLocationIds == choice.transitLocationIds else it.canStillMatch(choice)
    }
    return stillPossible.size > 1 && ride.choices.all(::wasOffered)
}
