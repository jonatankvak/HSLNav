package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.VehicleAnswer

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
internal fun MatchedRide.whenNotSure(): MatchedRide? {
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
internal fun Ride.canStillMatch(other: Ride): Boolean {
    val visited = transitLocationIds.toList()
    val otherVisited = other.transitLocationIds.toList()
    val both = minOf(visited.size, otherVisited.size)
    return visited.take(both) == otherVisited.take(both)
}
