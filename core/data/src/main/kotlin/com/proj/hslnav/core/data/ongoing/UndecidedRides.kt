package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.VehicleAnswer
import kotlin.math.abs

/** New locations can move the start of a ride a little after the player has answered. */
private const val SAME_RIDE_MILLIS = 10 * 60_000L

/** Asks which vehicle the player was on, because the answer changes which **Transit Locations** count. */
data class VehicleQuestion(val ride: MatchedRide) {
    init {
        require(ride.options.all { it.vehicle != null }) {
            "VehicleQuestion requires a vehicle on every option"
        }
    }

    val rideStartedAtEpochMillis: Long = ride.startedAtEpochMillis

    /** One for each choice: the best match of the vehicles behind it. [optionsToShow] has the order for the screen. */
    val options: List<Ride> = ride.choices

    /** Every ride behind the choice [option]. They count the same **Transit Locations**. */
    fun ridesOf(option: Ride): List<Ride> = ride.options.filter { it.transitLocationIds == option.transitLocationIds }

    /** What to answer when the player picks [option]. */
    fun choiceOf(option: Ride): VehicleChoice.Vehicles =
        VehicleChoice.Vehicles(ridesOf(option).mapNotNull { it.vehicle?.id })

    /**
     * True when this question was about [ride], although its start or its vehicles can have changed since.
     *
     * @param rides every ride of the **Ongoing Journey**, so that a question about a ride that has become
     * clear is not taken for one about the next ride.
     */
    fun isAbout(ride: MatchedRide, rides: List<MatchedRide>): Boolean {
        val asked = this.ride.vehicleIds
        return ride.vehicleIds.any(asked::contains) && rides.askedAbout(rideStartedAtEpochMillis, asked) == ride
    }
}

/**
 * Everything the player's answers decide about the **Undecided Rides** of an **Ongoing Journey**,
 * following the rules in `docs/adr/0004-ride-based-journeys.md`.
 *
 * @param matches as they came from the matcher, without any answers.
 * @param answers every saved answer, oldest first.
 */
internal class UndecidedRides(private val matches: RideMatches, private val answers: List<VehicleAnswer>) {
    /** The last answer that still fits decides, among the vehicles that the answers have left. */
    val answered: RideMatches = matches.settle { ride ->
        val aboutRide = answers.filter { it.isAbout(ride) }
        val left = ride.leftBy(aboutRide) ?: return@settle ride
        val answer = aboutRide.lastOrNull { it.stillAnswers(left) } ?: return@settle left
        when {
            answer.isNotSure -> left.whenNotSure()
            // The chosen vehicles went different ways, so only the player can tell which of them it was.
            left.needsAnswer() -> left
            else -> left.copy(options = answer.chosenIn(left))
        }
    }

    /** What only the player can tell. The unseen part of a **Pending Ride** is checked first. */
    val questions: List<VehicleQuestion> = answered.rides
        .filter { it.status != RideStatus.PENDING && it.needsAnswer() }
        .map(::VehicleQuestion)

    /**
     * The answer to save when the player picks [choice] for the ride that started around
     * [rideStartedAtEpochMillis]. Null when that ride has no open question, such as after a second tap.
     */
    fun answerFor(rideStartedAtEpochMillis: Long, choice: VehicleChoice): VehicleAnswer? =
        questionAt(rideStartedAtEpochMillis, choice)?.let { question ->
            VehicleAnswer(
                rideStartedAtEpochMillis = question.rideStartedAtEpochMillis,
                offered = question.options.map { question.choiceOf(it).vehicleIds },
                chosen = choice.vehicleIds,
            )
        }

    /** The rides to accept: a **Verified Ride** whose question was never answered counts as "Not sure". */
    fun settled(): RideMatches = answered.settle { ride ->
        if (ride.status == RideStatus.VERIFIED && ride.isUndecided) ride.whenNotSure() else ride
    }

    /**
     * Several rides can start at the same time. Then it is the last one, like the notification and
     * [OngoingJourney.activeQuestion]. When a vehicle that dropped out has moved the start, it is the
     * closest ride. That is looked for among all [matches], also the answered ones, so that a second tap
     * never answers the question about the next ride.
     */
    private fun questionAt(rideStartedAtEpochMillis: Long, choice: VehicleChoice): VehicleQuestion? =
        questions.lastOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }
            ?: matches.rides.closestTo(rideStartedAtEpochMillis) { ride ->
                choice.vehicleIds.count { it !in ride.vehicleIds }
            }?.let { closest ->
                questions.lastOrNull { question ->
                    val belongsToClosest = question.ride.options.all { it in closest.options }
                    val hasVehicles = choice == VehicleChoice.NotSure ||
                        question.ride.vehicleIds.any(choice.vehicleIds::contains)
                    belongsToClosest && hasVehicles
                }
            }

    private fun VehicleAnswer.isAbout(ride: MatchedRide): Boolean =
        matches.rides.askedAbout(rideStartedAtEpochMillis, asked = offered.flatten().toSet()) == ride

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
}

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

/** True while one vehicle is at most behind the other, so that both may still serve the same **Transit Locations**. */
private fun Ride.canStillMatch(other: Ride): Boolean {
    val visited = transitLocationIds.toList()
    val otherVisited = other.transitLocationIds.toList()
    val both = minOf(visited.size, otherVisited.size)
    return visited.take(both) == otherVisited.take(both)
}

/** It is saved without any chosen vehicle. */
private val VehicleAnswer.isNotSure: Boolean get() = chosen.isEmpty()

/** The vehicles of the other choices. "Not sure" turns down none. */
private val VehicleAnswer.turnedDown: List<LiveVehicleId>
    get() = if (isNotSure) emptyList() else offered.flatten().filterNot(chosen::contains)

/** The rides of the chosen vehicles that are still possible. */
private fun VehicleAnswer.chosenIn(ride: MatchedRide): List<Ride> = ride.options.filter { it.vehicle?.id in chosen }

/** Null for "Not sure", and when one of the chosen vehicles is no longer possible. */
private fun VehicleAnswer.allChosenIn(ride: MatchedRide): List<Ride>? =
    chosenIn(ride).takeIf { !isNotSure && it.size == chosen.size }

/**
 * False when the player now has something else to choose from. An answer still counts when the
 * vehicles turn out to serve the same **Transit Locations**, because it also decides the route.
 */
private fun VehicleAnswer.stillAnswers(ride: MatchedRide): Boolean =
    if (isNotSure) leavesUnsure(ride) else chosenIn(ride).isNotEmpty()

/** "Not sure" means nothing once only one of the choices is left. */
private fun VehicleAnswer.leavesUnsure(ride: MatchedRide): Boolean {
    val stillPossible = offered.mapNotNull { ids ->
        ids.firstNotNullOfOrNull { id -> ride.options.find { it.vehicle?.id == id } }
    }
    val isOver = ride.status != RideStatus.ONGOING
    fun wasOffered(choice: Ride) = stillPossible.any {
        if (isOver) it.transitLocationIds == choice.transitLocationIds else it.canStillMatch(choice)
    }
    return stillPossible.size > 1 && ride.choices.all(::wasOffered)
}

/**
 * The ride that the player was asked about, when the question named the [asked] vehicles. The next
 * ride can start soon and have the same vehicles, so only the closest one counts. When two start at
 * the same time, it is the one whose vehicles are most like those in the question.
 */
private fun List<MatchedRide>.askedAbout(rideStartedAtEpochMillis: Long, asked: Set<LiveVehicleId>): MatchedRide? =
    closestTo(rideStartedAtEpochMillis) { ride ->
        (ride.vehicleIds - asked).size + (asked - ride.vehicleIds).size
    }

/**
 * The closest ride whose start is within [SAME_RIDE_MILLIS] (and no farther than its end, so an
 * earlier ride does not absorb an answer meant for a missing later one). Ties break by [tieBreaker].
 */
private fun List<MatchedRide>.closestTo(
    rideStartedAtEpochMillis: Long,
    tieBreaker: (MatchedRide) -> Int,
): MatchedRide? {
    fun fromStart(ride: MatchedRide) =
        ride.options.minOf { abs(it.boardingStop.visitedAtEpochMillis - rideStartedAtEpochMillis) }
    return filter { ride ->
        val fromEnd = abs(ride.endedAtEpochMillis - rideStartedAtEpochMillis)
        fromStart(ride) <= minOf(fromEnd, SAME_RIDE_MILLIS)
    }.minWithOrNull(compareBy(::fromStart).thenBy(tieBreaker))
}

/** Empty after "Not sure". */
private val MatchedRide.vehicleIds: Set<LiveVehicleId>
    get() = options.mapNotNull { it.vehicle?.id }.toSet()

/** From every option, so that a question keeps its time when another vehicle becomes the best match. */
private val MatchedRide.startedAtEpochMillis: Long
    get() = options.minOf { it.boardingStop.visitedAtEpochMillis }
