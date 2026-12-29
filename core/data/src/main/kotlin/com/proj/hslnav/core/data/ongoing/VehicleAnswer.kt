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

/**
 * @property offered the vehicles behind each choice, the shown one first. The others had served the
 * same **Transit Locations**, so they can stand in for it.
 * @property chosen null for "Not sure".
 */
internal data class VehicleAnswer(
    val rideStartedAtEpochMillis: Long,
    val offered: List<List<LiveVehicleId>>,
    val chosen: LiveVehicleId?,
) {
    constructor(question: VehicleQuestion, chosen: LiveVehicleId?) : this(
        rideStartedAtEpochMillis = question.rideStartedAtEpochMillis,
        offered = question.ride.options.groupBy(Ride::transitLocationIds).values
            .map { alike -> alike.mapNotNull { it.vehicle?.id } },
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
        if (chosen == null) leavesUnsure(ride) else chosenIn(ride) != null

    /** Null for "Not sure", and when the choice does not tell which vehicle it was any more. */
    fun chosenIn(ride: MatchedRide): Ride? = chosen?.let { id ->
        ride.firstOptionOf(listOf(id)) ?: standInFor(id, ride)
    }

    /**
     * Another vehicle of the same choice. When the vehicles the player did not turn down went
     * different ways, only the player can tell which of them it was.
     */
    private fun standInFor(id: LiveVehicleId, ride: MatchedRide): Ride? {
        val (alike, turnedDown) = offered.partition { id in it }
        val left = ride.options.filterNot { it.vehicle?.id in turnedDown.flatten() }
        return ride.firstOptionOf(alike.flatten())?.takeUnless { ride.copy(options = left).needsAnswer() }
    }

    /** "Not sure" means nothing once only one of the choices is left. */
    private fun leavesUnsure(ride: MatchedRide): Boolean {
        val stillPossible = offered.mapNotNull(ride::firstOptionOf)
        val isOver = ride.status != RideStatus.ONGOING
        fun wasOffered(choice: Ride) = stillPossible.any {
            if (isOver) it.transitLocationIds == choice.transitLocationIds else it.canStillMatch(choice)
        }
        return stillPossible.size > 1 && ride.choices.all(::wasOffered)
    }
}

private fun MatchedRide.firstOptionOf(vehicleIds: List<LiveVehicleId>): Ride? =
    vehicleIds.firstNotNullOfOrNull { id -> options.find { it.vehicle?.id == id } }

/** From every option, so that a question keeps its time when another vehicle becomes the best match. */
internal val MatchedRide.startedAtEpochMillis: Long
    get() = options.minOf { it.boardingStop.visitedAtEpochMillis }

/** Leaves only the chosen vehicle, or for "Not sure" what the vehicles share. */
internal fun RideMatches.withAnswers(answers: List<VehicleAnswer>): RideMatches = settle { ride ->
    val answer = answers.lastOrNull { it.rideIn(rides) == ride }
    val chosen = answer?.chosenIn(ride)
    when {
        answer == null -> ride
        chosen == null -> ride.whenNotSure()
        else -> ride.copy(options = listOf(chosen))
    }
}

/** Treats **Verified Rides** whose question was never answered as "Not sure". */
internal fun RideMatches.withoutQuestions(): RideMatches = settle { ride ->
    if (ride.status == RideStatus.VERIFIED && ride.isUndecided) ride.whenNotSure() else ride
}

/**
 * Null when the vehicles share nothing. Before the ride is verified, they can still come to a shared
 * **Transit Location** and its offline part can still fail, so only the vehicles are forgotten.
 */
private fun MatchedRide.whenNotSure(): MatchedRide? {
    val shared = unsureRide()
    return when {
        shared != null -> copy(options = listOf(shared))
        status != RideStatus.VERIFIED -> copy(options = options.map { it.copy(vehicle = null) })
        else -> null
    }
}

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
        .map(::VehicleQuestion)

/**
 * False after "Not sure", and while the ride goes on and some vehicles are only behind: that can
 * still become clear by itself.
 */
internal fun MatchedRide.needsAnswer(): Boolean = when {
    options.all { it.vehicle == null } -> false
    status == RideStatus.ONGOING -> {
        val furthest = choices.maxBy { it.transitLocationIds.size }
        choices.any { !it.canStillMatch(furthest) }
    }
    else -> isUndecided
}

/** True while one vehicle is at most behind the other, so that both may still serve the same **Transit Locations**. */
private fun Ride.canStillMatch(other: Ride): Boolean {
    val visited = transitLocationIds.toList()
    val otherVisited = other.transitLocationIds.toList()
    val both = minOf(visited.size, otherVisited.size)
    return visited.take(both) == otherVisited.take(both)
}
