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
internal const val SAME_RIDE_MILLIS = 10 * 60_000L

/**
 * Matches a tapped question by exact [rideStartedAtEpochMillis], or falls back to the closest ride
 * across all [allRides] within [SAME_RIDE_MILLIS] if a vehicle dropout shifted the start time
 * slightly. Comparing against [allRides] (not just unanswered questions) ensures a duplicate or
 * stale tap on an already-resolved ride never misattributes to the next ride.
 */
internal fun List<VehicleQuestion>.findMatching(
    rideStartedAtEpochMillis: Long,
    vehicleId: LiveVehicleId?,
    allRides: List<MatchedRide>,
): VehicleQuestion? = firstOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }
    ?: allRides
        .filter { ride ->
            val fromStart = ride.options.minOf { abs(it.boardingStop.visitedAtEpochMillis - rideStartedAtEpochMillis) }
            val fromEnd = abs(ride.endedAtEpochMillis - rideStartedAtEpochMillis)
            fromStart <= minOf(fromEnd, SAME_RIDE_MILLIS)
        }
        .minByOrNull { ride ->
            ride.options.minOf { abs(it.boardingStop.visitedAtEpochMillis - rideStartedAtEpochMillis) }
        }
        ?.let { closestRaw ->
            firstOrNull { question ->
                val belongsToClosest = question.ride.options.all { it in closestRaw.options }
                val hasVehicle = vehicleId == null || question.ride.options.any { it.vehicle?.id == vehicleId }
                belongsToClosest && hasVehicle
            }
        }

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

    /** The vehicles of the other choices. "Not sure" turns down none. */
    val turnedDown: List<LiveVehicleId>
        get() = if (chosen == null) emptyList() else offered.filterNot { chosen in it }.flatten()

    /** The next ride can start soon and have the same vehicles, so only the closest one counts. */
    fun isAbout(ride: MatchedRide, rides: List<MatchedRide>): Boolean =
        rides.filter(::canBeAbout).minByOrNull(::millisFromStartOf) == ride

    /** When its own ride no longer counts, the closest one can be the ride that ended just before it. */
    private fun canBeAbout(ride: MatchedRide): Boolean {
        val fromEnd = abs(ride.endedAtEpochMillis - rideStartedAtEpochMillis)
        return millisFromStartOf(ride) <= minOf(fromEnd, SAME_RIDE_MILLIS)
    }

    /** From the closest vehicle, because the one that started the ride may be turned down already. */
    private fun millisFromStartOf(ride: MatchedRide): Long =
        ride.options.minOf { abs(it.boardingStop.visitedAtEpochMillis - rideStartedAtEpochMillis) }

    fun hasChosenOneOf(ride: MatchedRide): Boolean = chosen != null && ride.options.any { it.vehicle?.id == chosen }

    /**
     * False when the player now has something else to choose from. An answer still counts when the
     * vehicles turn out to serve the same **Transit Locations**, because it also decides the route.
     */
    fun stillAnswers(ride: MatchedRide): Boolean =
        if (chosen == null) leavesUnsure(ride) else chosenIn(ride) != null

    /**
     * Leaves only the chosen vehicle, or for "Not sure" what the vehicles share. When the chosen one
     * is no longer possible and the others went different ways, only the player can tell which it was.
     */
    fun applyTo(ride: MatchedRide): MatchedRide? {
        val choice = chosenIn(ride)
        return when {
            choice == null -> ride.whenNotSure()
            choice.vehicle?.id != chosen && ride.needsAnswer() -> ride
            else -> ride.copy(options = listOf(choice))
        }
    }

    /** The chosen vehicle, or else another one of the same choice. Null for "Not sure". */
    private fun chosenIn(ride: MatchedRide): Ride? = chosen?.let { id ->
        ride.firstOptionOf(listOf(id) + offered.filter { id in it }.flatten())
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

/**
 * Decides among the vehicles that no answer has turned down. A chosen vehicle can be impossible for
 * a while. When it is back, it counts more than a "Not sure" about the others.
 */
internal fun RideMatches.withAnswers(answers: List<VehicleAnswer>): RideMatches = settle { ride ->
    val aboutRide = answers.filter { it.isAbout(ride, rides) }
    val left = ride.leftBy(aboutRide)
    val answer = left?.let {
        aboutRide.lastOrNull { it.hasChosenOneOf(left) } ?: aboutRide.lastOrNull { it.stillAnswers(left) }
    }
    if (answer == null) left ?: ride else answer.applyTo(left)
}

/**
 * Without the vehicles the player has turned down. They can change their mind when they are asked
 * again, so the last answer about a vehicle counts. Null when none of the vehicles they were asked
 * about is left, because then the answers were wrong and turn down nothing.
 */
private fun MatchedRide.leftBy(answers: List<VehicleAnswer>): MatchedRide? {
    val turnedDown = answers.fold(emptySet<LiveVehicleId>()) { vehicles, answer ->
        vehicles - answer.offered.flatten().toSet() + answer.turnedDown
    }
    val left = options.filterNot { it.vehicle?.id in turnedDown }
    val offered = answers.flatMap { it.offered.flatten() }
    return if (left.any { it.vehicle?.id in offered }) copy(options = left) else null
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
