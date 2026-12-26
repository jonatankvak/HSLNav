package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus

/**
 * Turns candidates from all vehicles into the rides the player took. The player can only be on one
 * vehicle at a time, so candidates that overlap are alternatives, or one ride followed by another.
 */
internal fun List<RideCandidate.Accepted>.toMatchedRides(): List<MatchedRide> {
    val remaining = filter { candidate -> none { it.outlasts(candidate) } }
        .sortedWith(compareBy({ it.startMillis }, { it.endMillis }))
    val groups = mutableListOf<MutableList<RideCandidate.Accepted>>()
    remaining.forEach { candidate ->
        val previous = groups.lastOrNull()
        val trimmed = if (previous == null || candidate.isAlternativeTo(previous.first())) {
            candidate
        } else {
            candidate.after(previous.maxOf { it.endMillis })
        }
        when {
            trimmed == null -> Unit
            previous != null && trimmed.isAlternativeTo(previous.first()) -> previous += trimmed
            else -> groups += mutableListOf(trimmed)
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
    overlaps(other) &&
        !(hasStopsBefore(other) || hasStopsAfter(other)) &&
        !(other.hasStopsBefore(this) || other.hasStopsAfter(this))

private fun RideCandidate.Accepted.overlaps(other: RideCandidate.Accepted): Boolean =
    minOf(endMillis, other.endMillis) - maxOf(startMillis, other.startMillis) > RideLimits.SAME_TIME_MILLIS

/** The **Boarding Stop** does not count: whichever vehicle arrives first is seen there for longer. */
private fun RideCandidate.Accepted.hasStopsBefore(other: RideCandidate.Accepted): Boolean =
    ride.stops.drop(1).any { it.visitedAtEpochMillis < other.startMillis - RideLimits.SAME_TIME_MILLIS }

private fun RideCandidate.Accepted.hasStopsAfter(other: RideCandidate.Accepted): Boolean =
    ride.stops.any { it.visitedAtEpochMillis > other.endMillis + RideLimits.SAME_TIME_MILLIS }

/** The part of a ride that comes after an earlier one, or null when it is not a ride of its own. */
private fun RideCandidate.Accepted.after(previousEndMillis: Long): RideCandidate.Accepted? {
    if (startMillis >= previousEndMillis) return this
    val stops = ride.stops.filter { it.visitedAtEpochMillis >= previousEndMillis - RideLimits.SAME_TIME_MILLIS }
    return if (stops.size < 2) null else copy(ride = Ride(ride.vehicle, stops), startMillis = previousEndMillis)
}

private fun List<RideCandidate.Accepted>.toMatchedRide(): MatchedRide {
    val bestFirst = sortedBy { it.mismatch }
    return MatchedRide(
        status = when {
            any { it.status == RideStatus.ONGOING } -> RideStatus.ONGOING
            any { it.status == RideStatus.PENDING } -> RideStatus.PENDING
            else -> RideStatus.VERIFIED
        },
        // Vehicles that count the same stops need no question. Coupled Metro units always do.
        options = bestFirst
            .distinctBy { candidate -> candidate.ride.stops.map { it.stop.location.id } }
            .map { it.ride },
    )
}
