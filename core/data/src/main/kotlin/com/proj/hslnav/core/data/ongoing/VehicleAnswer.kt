package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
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

    /**
     * The ride it was about, or null when the player now has something else to choose from. The next
     * ride can start soon and have the same vehicles, so only the closest one counts.
     */
    fun rideIn(rides: List<MatchedRide>): MatchedRide? = rides.minByOrNull(::millisFrom)
        ?.takeIf { millisFrom(it) <= SAME_RIDE_MILLIS && stillAnswers(it) }

    private fun millisFrom(ride: MatchedRide): Long = abs(ride.startedAtEpochMillis - rideStartedAtEpochMillis)

    /**
     * An answer still counts when the vehicles turn out to serve the same **Transit Locations**,
     * because it also decides the route.
     */
    private fun stillAnswers(ride: MatchedRide): Boolean =
        if (chosen == null) leavesUnsure(ride) else chosen in ride.options.vehicleIds()

    /** "Not sure" means nothing once only one of the offered vehicles is left. */
    private fun leavesUnsure(ride: MatchedRide): Boolean {
        val stillPossible = ride.options.filter { it.vehicle?.id in offered }
        val isOver = ride.status != RideStatus.ONGOING
        fun wasOffered(choice: Ride) = stillPossible.any {
            if (isOver) it.transitLocationIds == choice.transitLocationIds else it.canStillMatch(choice)
        }
        return stillPossible.size > 1 && ride.choices.all(::wasOffered)
    }
}

/** From every option, so that a question keeps its time when another vehicle becomes the best match. */
private val MatchedRide.startedAtEpochMillis: Long
    get() = options.minOf { it.boardingStop.visitedAtEpochMillis }

private fun List<Ride>.vehicleIds(): Set<LiveVehicleId> = mapNotNullTo(linkedSetOf()) { it.vehicle?.id }

/** Leaves only the chosen vehicle, or for "Not sure" what the vehicles share. */
internal fun RideMatches.withAnswers(answers: List<VehicleAnswer>): RideMatches = settle { ride ->
    val answer = answers.lastOrNull { it.rideIn(rides) == ride }
    when {
        answer == null -> ride
        answer.chosen == null -> ride.whenNotSure()
        else -> ride.copy(options = ride.options.filter { it.vehicle?.id == answer.chosen }.take(1))
    }
}

/** Treats **Verified Rides** whose question was never answered as "Not sure". */
internal fun RideMatches.withoutQuestions(): RideMatches = settle { ride ->
    if (ride.status == RideStatus.VERIFIED && ride.isUndecided) ride.whenNotSure() else ride
}

private fun MatchedRide.whenNotSure(): MatchedRide? = unsureRide()?.let { copy(options = listOf(it)) }

/** A ride that [change] leaves nothing of is rejected, so that the player is told why. */
private fun RideMatches.settle(change: (MatchedRide) -> MatchedRide?): RideMatches {
    val nothingShared = mutableListOf<RejectedRide>()
    val settled = rides.mapNotNull { ride ->
        change(ride).also { if (it == null) nothingShared += ride.asNothingShared() }
    }
    return copy(
        rides = settled,
        rejected = (rejected + nothingShared).sortedBy(RejectedRide::startedAtEpochMillis),
    )
}

private fun MatchedRide.asNothingShared() = RejectedRide(
    vehicle = null,
    reason = RideRejectionReason.NOTHING_SHARED,
    startedAtEpochMillis = startedAtEpochMillis,
    endedAtEpochMillis = endedAtEpochMillis,
)

/** What only the player can tell. The unseen part of a **Pending Ride** is checked first. */
internal fun List<MatchedRide>.questions(): List<VehicleQuestion> =
    filter { it.status != RideStatus.PENDING && it.needsAnswer() }
        .map { VehicleQuestion(it.startedAtEpochMillis, it.choices) }

/** False while the ride goes on and some vehicles are only behind: that can still become clear by itself. */
internal fun MatchedRide.needsAnswer(): Boolean {
    if (status != RideStatus.ONGOING) return isUndecided
    val furthest = choices.maxBy { it.transitLocationIds.size }
    return choices.any { !it.canStillMatch(furthest) }
}

/** True while one vehicle is at most behind the other, so that both may still serve the same **Transit Locations**. */
private fun Ride.canStillMatch(other: Ride): Boolean {
    val visited = transitLocationIds.toList()
    val otherVisited = other.transitLocationIds.toList()
    val both = minOf(visited.size, otherVisited.size)
    return visited.take(both) == otherVisited.take(both)
}
