package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import kotlin.math.abs

/** New locations can move the start of a ride a little after the player has answered. */
private const val SAME_RIDE_MILLIS = 10 * 60_000L

/** @property chosen null for "Not sure". */
internal data class VehicleAnswer(
    val rideStartedAtEpochMillis: Long,
    val offered: Set<LiveVehicleId>,
    val chosen: LiveVehicleId?,
) {
    constructor(question: VehicleQuestion, chosen: LiveVehicleId?) : this(
        rideStartedAtEpochMillis = question.rideStartedAtEpochMillis,
        offered = question.options.vehicleIds(),
        chosen = chosen,
    )

    /** False when the player now has other vehicles to choose from. */
    fun answers(ride: MatchedRide): Boolean {
        val options = ride.options.vehicleIds()
        return abs(ride.startedAtEpochMillis - rideStartedAtEpochMillis) <= SAME_RIDE_MILLIS &&
            if (chosen == null) offered.containsAll(options) else chosen in options
    }
}

private val MatchedRide.startedAtEpochMillis: Long
    get() = options.minOf { it.boardingStop.visitedAtEpochMillis }

private fun List<Ride>.vehicleIds(): Set<LiveVehicleId> = mapNotNullTo(linkedSetOf()) { it.vehicle?.id }

/** Leaves only the chosen vehicle, or the shared **Stops**. Drops a ride that has none. */
internal fun List<MatchedRide>.withAnswers(answers: List<VehicleAnswer>): List<MatchedRide> = mapNotNull { ride ->
    val answer = if (ride.isUndecided) answers.lastOrNull { it.answers(ride) } else null
    when {
        answer == null -> ride
        answer.chosen == null -> ride.sharedRide()?.let { ride.copy(options = listOf(it)) }
        else -> ride.copy(options = ride.options.filter { it.vehicle?.id == answer.chosen }.take(1))
    }
}

/** What is still unclear. A ride that goes on can still become clear by itself. */
internal fun List<MatchedRide>.questions(): List<VehicleQuestion> =
    filter { it.isUndecided && it.status != RideStatus.PENDING }
        .map { VehicleQuestion(it.startedAtEpochMillis, it.options) }
