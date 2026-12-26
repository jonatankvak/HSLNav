package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.TransitMode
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
                previous == null || previous.none { it.overlaps(candidate) } -> groups += mutableListOf(candidate)
                candidate.isAlternativeTo(previous.first()) -> previous += candidate
                else -> candidate.after(previous.maxOf { it.onBoard.last })?.let { groups += mutableListOf(it) }
            }
        }
    return groups.map { it.toMatchedRide() }
}

/** Splits off the candidates that needed an onward ride and did not get one. */
internal fun List<RideCandidate.Accepted>.partitionByOnwardRide(): Pair<
    List<RideCandidate.Accepted>,
    List<RideCandidate.Accepted>,
    > {
    val kept = mutableListOf<RideCandidate.Accepted>()
    val (needing, proven) = partition { it.needsOnwardRide }
    kept += proven
    // Latest first, because the onward ride can need one of its own.
    val dropped = needing.sortedByDescending { it.onBoard.last }.filterNot { candidate ->
        val hasOnwardRide = kept.any { it.continuesFrom(candidate) }
        if (hasOnwardRide) kept += candidate
        hasOnwardRide
    }
    return kept to dropped
}

private fun RideCandidate.Accepted.continuesFrom(earlier: RideCandidate.Accepted): Boolean {
    val exit = earlier.ride.exitStop.stop.location.position
    val boarding = ride.boardingStop.stop.location.position
    val radius = if (ride.vehicle?.mode == TransitMode.METRO) {
        RideLimits.METRO_STATION_RADIUS_METERS
    } else {
        RideLimits.EXIT_RADIUS_METERS
    }
    return exit.distanceMetersTo(boarding) <= radius &&
        onBoard.first in earlier.onBoard.last..earlier.window.last + RideLimits.ON_FOOT_WINDOW_MILLIS
}

/** True when the player was with this vehicle for the whole of [other], and at more stops before or after. */
private fun RideCandidate.Accepted.outlasts(other: RideCandidate.Accepted): Boolean {
    val coversMoreStops = hasStopsBefore(other) || hasStopsAfter(other)
    val coversFewerStops = other.hasStopsBefore(this) || other.hasStopsAfter(this)
    return this !== other && overlaps(other) && coversMoreStops && !coversFewerStops
}

private fun RideCandidate.Accepted.isAlternativeTo(other: RideCandidate.Accepted): Boolean =
    !(hasStopsBefore(other) || hasStopsAfter(other)) && !(other.hasStopsBefore(this) || other.hasStopsAfter(this))

private fun RideCandidate.Accepted.overlaps(other: RideCandidate.Accepted): Boolean {
    val shared = minOf(onBoard.last, other.onBoard.last) - maxOf(onBoard.first, other.onBoard.first)
    val shortest = minOf(onBoard.last - onBoard.first, other.onBoard.last - other.onBoard.first)
    return shared > 0 && shared >= minOf(RideLimits.SAME_TIME_MILLIS, shortest / 2)
}

private fun RideCandidate.Accepted.hasStopsBefore(other: RideCandidate.Accepted): Boolean =
    ride.stops.drop(1).any { it.visitedAtEpochMillis < other.onBoard.first - RideLimits.SAME_TIME_MILLIS }

private fun RideCandidate.Accepted.hasStopsAfter(other: RideCandidate.Accepted): Boolean =
    ride.stops.any { it.visitedAtEpochMillis > other.onBoard.last + RideLimits.SAME_TIME_MILLIS }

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
