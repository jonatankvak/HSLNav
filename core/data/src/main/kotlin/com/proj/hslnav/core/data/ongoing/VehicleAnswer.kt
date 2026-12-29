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
 * @property offered the vehicles behind each choice, which had served the same **Transit Locations**.
 * @property chosen every vehicle behind the player's choice, or none for "Not sure".
 */
internal data class VehicleAnswer(
    val rideStartedAtEpochMillis: Long,
    val offered: List<List<LiveVehicleId>>,
    val chosen: List<LiveVehicleId>,
) {
    constructor(question: VehicleQuestion, chosen: List<LiveVehicleId>) : this(
        rideStartedAtEpochMillis = question.rideStartedAtEpochMillis,
        offered = question.options.map(question::vehicleIdsOf),
        chosen = chosen,
    )

    /** The vehicles of the other choices. "Not sure" turns down none. */
    val turnedDown: List<LiveVehicleId>
        get() = if (chosen.isEmpty()) emptyList() else offered.flatten().filterNot(chosen::contains)

    /**
     * The next ride can start soon and have the same vehicles, so only the closest one counts. When two
     * start at the same time, it is the one whose vehicles are most like those in the question.
     */
    fun isAbout(ride: MatchedRide, rides: List<MatchedRide>): Boolean =
        rides.filter(::canBeAbout).minWithOrNull(compareBy(::millisFromStartOf, ::otherVehiclesIn)) == ride

    /** When its own ride no longer counts, the closest one can be the ride that ended just before it. */
    private fun canBeAbout(ride: MatchedRide): Boolean {
        val fromEnd = abs(ride.endedAtEpochMillis - rideStartedAtEpochMillis)
        return millisFromStartOf(ride) <= minOf(fromEnd, SAME_RIDE_MILLIS)
    }

    /** From the closest vehicle, because the one that started the ride may be turned down already. */
    private fun millisFromStartOf(ride: MatchedRide): Long =
        ride.options.minOf { abs(it.boardingStop.visitedAtEpochMillis - rideStartedAtEpochMillis) }

    /** How many vehicles are only in [ride] or only in the question. */
    private fun otherVehiclesIn(ride: MatchedRide): Int {
        val inRide = ride.options.mapNotNull { it.vehicle?.id }.toSet()
        val inQuestion = offered.flatten().toSet()
        return (inRide - inQuestion).size + (inQuestion - inRide).size
    }

    /** The rides of the chosen vehicles that are still possible. */
    fun chosenIn(ride: MatchedRide): List<Ride> = ride.options.filter { it.vehicle?.id in chosen }

    /** Null for "Not sure", and when one of the chosen vehicles is no longer possible. */
    fun allChosenIn(ride: MatchedRide): List<Ride>? =
        chosenIn(ride).takeIf { chosen.isNotEmpty() && it.size == chosen.size }

    /**
     * False when the player now has something else to choose from. An answer still counts when the
     * vehicles turn out to serve the same **Transit Locations**, because it also decides the route.
     */
    fun stillAnswers(ride: MatchedRide): Boolean =
        if (chosen.isEmpty()) leavesUnsure(ride) else chosenIn(ride).isNotEmpty()

    /**
     * Leaves only the chosen vehicles, or for "Not sure" what the vehicles share. When the vehicles
     * went different ways after the answer, only the player can tell which of them it was.
     */
    fun applyTo(ride: MatchedRide): MatchedRide? = when {
        chosen.isEmpty() -> ride.whenNotSure()
        ride.needsAnswer() -> ride
        else -> ride.copy(options = chosenIn(ride))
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

/** The last answer that still fits decides, among the vehicles that the answers have left. */
internal fun RideMatches.withAnswers(answers: List<VehicleAnswer>): RideMatches = settle { ride ->
    val aboutRide = answers.filter { it.isAbout(ride, rides) }
    val left = ride.leftBy(aboutRide) ?: return@settle ride
    val answer = aboutRide.lastOrNull { it.stillAnswers(left) } ?: return@settle left
    answer.applyTo(left)
}

/**
 * Without the vehicles the player has turned down. They can change their mind when they are asked
 * again, so the last answer about a vehicle counts. While every vehicle of a choice is possible, one
 * that only appeared later is left out too.
 *
 * Null when none of the vehicles they were asked about is left, because then the answers were wrong
 * and turn down nothing.
 */
private fun MatchedRide.leftBy(answers: List<VehicleAnswer>): MatchedRide? {
    val turnedDown = answers.fold(emptySet<LiveVehicleId>()) { vehicles, answer ->
        vehicles - answer.offered.flatten().toSet() + answer.turnedDown
    }
    val left = options.filterNot { it.vehicle?.id in turnedDown }
    val offered = answers.flatMap { it.offered.flatten() }
    if (left.none { it.vehicle?.id in offered }) return null

    val rideLeft = copy(options = left)
    return copy(options = answers.mapNotNull { it.allChosenIn(rideLeft) }.lastOrNull() ?: left)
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
