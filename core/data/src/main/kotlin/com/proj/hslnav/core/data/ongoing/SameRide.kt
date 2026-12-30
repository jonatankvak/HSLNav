package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import kotlin.math.abs

/** New locations can move the start of a ride a little after the player has answered. */
internal const val SAME_RIDE_MILLIS = 10 * 60_000L

/**
 * Matches a tapped question by exact [rideStartedAtEpochMillis] (preferring the last one, like the
 * notification and [OngoingJourney.activeQuestion]), or falls back to the closest ride across all
 * [allRides] within [SAME_RIDE_MILLIS] if a vehicle dropout shifted the start time slightly.
 * Comparing against [allRides] ensures a duplicate or stale tap on an already-resolved ride never
 * misattributes to the next ride.
 */
internal fun List<VehicleQuestion>.findMatching(
    rideStartedAtEpochMillis: Long,
    choice: VehicleChoice,
    allRides: List<MatchedRide>,
): VehicleQuestion? = lastOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }
    ?: allRides.closestTo(rideStartedAtEpochMillis) { ride ->
        choice.vehicleIds.count { it !in ride.vehicleIds }
    }?.let { closestRaw ->
        lastOrNull { question ->
            val belongsToClosest = question.ride.options.all { it in closestRaw.options }
            val hasVehicles = choice == VehicleChoice.NotSure ||
                question.ride.vehicleIds.any(choice.vehicleIds::contains)
            belongsToClosest && hasVehicles
        }
    }

/**
 * The closest ride whose start is within [SAME_RIDE_MILLIS] (and no farther than its end, so an
 * earlier ride does not absorb an answer meant for a missing later one). Ties break by [tieBreaker].
 */
internal fun List<MatchedRide>.closestTo(
    rideStartedAtEpochMillis: Long,
    tieBreaker: (MatchedRide) -> Int,
): MatchedRide? = filter { ride ->
    val fromStart = ride.options.minOf { abs(it.boardingStop.visitedAtEpochMillis - rideStartedAtEpochMillis) }
    val fromEnd = abs(ride.endedAtEpochMillis - rideStartedAtEpochMillis)
    fromStart <= minOf(fromEnd, SAME_RIDE_MILLIS)
}.minWithOrNull(
    compareBy<MatchedRide> { ride ->
        ride.options.minOf { abs(it.boardingStop.visitedAtEpochMillis - rideStartedAtEpochMillis) }
    }.thenBy(tieBreaker),
)

/**
 * The ride that the player was asked about, when the question named the [asked] vehicles. The next
 * ride can start soon and have the same vehicles, so only the closest one counts. When two start at
 * the same time, it is the one whose vehicles are most like those in the question.
 */
internal fun List<MatchedRide>.askedAbout(rideStartedAtEpochMillis: Long, asked: Set<LiveVehicleId>): MatchedRide? =
    closestTo(rideStartedAtEpochMillis) { ride ->
        (ride.vehicleIds - asked).size + (asked - ride.vehicleIds).size
    }

/**
 * True when this question was about [ride], although its start or its vehicles can have changed since.
 *
 * @param rides every ride of the **Ongoing Journey**, so that a question about a ride that has become
 * clear is not taken for one about the next ride.
 */
fun VehicleQuestion.isAbout(ride: MatchedRide, rides: List<MatchedRide>): Boolean {
    val asked = this.ride.vehicleIds
    return ride.vehicleIds.any(asked::contains) && rides.askedAbout(rideStartedAtEpochMillis, asked) == ride
}

/** Empty after "Not sure". */
private val MatchedRide.vehicleIds: Set<LiveVehicleId>
    get() = options.mapNotNull { it.vehicle?.id }.toSet()

/** From every option, so that a question keeps its time when another vehicle becomes the best match. */
internal val MatchedRide.startedAtEpochMillis: Long
    get() = options.minOf { it.boardingStop.visitedAtEpochMillis }
