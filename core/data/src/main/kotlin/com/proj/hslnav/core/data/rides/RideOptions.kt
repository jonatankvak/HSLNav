package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.distanceMetersTo

/**
 * Turns candidates from all vehicles into the rides the player took. Candidates that were on board
 * at the same time are alternatives, or one ride followed by another.
 */
internal fun List<RideCandidate.Accepted>.toMatchedRides(): List<MatchedRide> {
    val groups = mutableListOf<MutableList<RideCandidate.Accepted>>()
    filter { candidate -> none { it.outlasts(candidate) } }
        .sortedWith(compareBy({ it.onBoard.first }, { it.onBoard.last }))
        .forEach { candidate ->
            val previous = groups.lastOrNull()
            when {
                previous == null -> groups += mutableListOf(candidate)
                previous.any { it.overlaps(candidate) } &&
                    previous.none { it.hasSameVehicleAs(candidate) } &&
                    candidate.isAlternativeTo(previous.first()) -> previous += candidate
                // On short rides, two trams close together barely overlap.
                previous.any { candidate.arrivesWhereItEnded(it) } -> Unit
                previous.none { it.overlaps(candidate) } -> groups += mutableListOf(candidate)
                else -> candidate.after(previous.maxOf { it.onBoard.last })?.let { groups += mutableListOf(it) }
            }
        }
    return groups.map { it.toMatchedRide() }
}

/** True when the player was with this vehicle for the whole of [other], and at more stops before or after. */
private fun RideCandidate.Accepted.outlasts(other: RideCandidate.Accepted): Boolean {
    val coversMoreStops = hasStopsBefore(other) || hasStopsAfter(other)
    val coversFewerStops = other.hasStopsBefore(this) || other.hasStopsAfter(this)
    return this !== other && overlaps(other) && coversMoreStops && !coversFewerStops
}

private fun RideCandidate.Accepted.isAlternativeTo(other: RideCandidate.Accepted): Boolean =
    !(hasStopsBefore(other) || hasStopsAfter(other)) && !(other.hasStopsBefore(this) || other.hasStopsAfter(this))

/**
 * One vehicle is never a choice with itself. It can have two candidates for the same time: a **Ride**
 * seen next to a Metro train that lost the player underground is also found from station to station.
 * Two stretches with a vehicle can both overlap another one that was close all the time.
 */
private fun RideCandidate.Accepted.hasSameVehicleAs(other: RideCandidate.Accepted): Boolean =
    ride.vehicle?.id == other.ride.vehicle?.id

private fun RideCandidate.Accepted.overlaps(other: RideCandidate.Accepted): Boolean {
    val shared = minOf(onBoard.last, other.onBoard.last) - maxOf(onBoard.first, other.onBoard.first)
    val shortest = minOf(onBoard.last - onBoard.first, other.onBoard.last - other.onBoard.first)
    return shared > 0 && shared >= minOf(RideLimits.SAME_TIME_MILLIS, shortest / 2)
}

private fun RideCandidate.Accepted.hasStopsBefore(other: RideCandidate.Accepted): Boolean =
    ride.stops.drop(1).any { it.visitedAtEpochMillis < other.onBoard.first - RideLimits.SAME_TIME_MILLIS }

private fun RideCandidate.Accepted.hasStopsAfter(other: RideCandidate.Accepted): Boolean =
    !arrivesWhereItEnded(other) &&
        ride.stops.any { it.visitedAtEpochMillis > other.onBoard.last + RideLimits.SAME_TIME_MILLIS }

/** The next vehicle on a line reaches the **Stop** where the player just got off the one before it. */
private fun RideCandidate.Accepted.arrivesWhereItEnded(other: RideCandidate.Accepted): Boolean {
    val distance = ride.exitStop.stop.location.position.distanceMetersTo(other.ride.exitStop.stop.location.position)
    return onBoard.first < other.onBoard.last && distance <= RideLimits.STOP_RADIUS_METERS
}

/** The part of a ride that comes after an earlier one, or null when nothing is left of it. */
private fun RideCandidate.Accepted.after(previousEndMillis: Long): RideCandidate.Accepted? {
    val boarding = ride.stops
        .indexOfLast { it.visitedAtEpochMillis <= previousEndMillis + RideLimits.SAME_TIME_MILLIS }
        .coerceAtLeast(0)
    val stops = ride.stops.drop(boarding)
    return if (stops.size < 2) {
        null
    } else {
        copy(ride = Ride(ride.vehicle, stops), onBoard = maxOf(onBoard.first, previousEndMillis)..onBoard.last)
    }
}

private fun List<RideCandidate.Accepted>.toMatchedRide() = MatchedRide(
    status = when {
        any { it.status == RideStatus.ONGOING } -> RideStatus.ONGOING
        any { it.status == RideStatus.PENDING } -> RideStatus.PENDING
        else -> RideStatus.VERIFIED
    },
    options = sortedBy { it.mismatch }.map { it.ride },
)
