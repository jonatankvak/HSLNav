package com.helstop.core.data.ongoing

import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.Ride
import com.helstop.core.model.RideStatus
import com.helstop.core.model.RideVehicle

/** Asks which vehicle the player was on, because the answer changes which **Transit Locations** count. */
data class VehicleQuestion(internal val ride: MatchedRide) {
    init {
        require(ride.options.all { it.vehicle != null }) {
            "VehicleQuestion requires a vehicle on every option"
        }
    }

    val rideStartedAtEpochMillis: Long = ride.startedAtEpochMillis

    /** One for each choice: the best match of the vehicles behind it. The best choice comes first. */
    internal val options: List<Ride> = ride.choices

    /** The question itself, such as "Which tram are you on?". */
    val title: String
        get() {
            val vehicle = ride.sharedMode?.vehicleNoun ?: "one"
            return "Which $vehicle ${if (ride.status == RideStatus.ONGOING) "are" else "were"} you on?"
        }

    /**
     * Why it is worth an answer.
     *
     * @param isBeforeReveal true when the journey is finished.
     */
    fun hint(isBeforeReveal: Boolean): String =
        if (isBeforeReveal) "Answer to see your rewards." else "Your answer decides which stops count."

    /**
     * What the player can pick besides [VehicleChoice.NotSure]: the [maxCount] choices that match best, in
     * an order that does not change while the player reaches for one.
     */
    fun choices(maxCount: Int = options.size): List<VehicleOption> = options.take(maxCount)
        .sortedWith(compareBy(byRoute) { option -> ridesOf(option).minWith(byRoute) })
        .map { option ->
            val routes = routesOf(option)
            val stops = stopsThatTellApart(option)
            VehicleOption(
                choice = choiceOf(option),
                route = ridesOf(option).mapNotNull { it.vehicle?.route }.distinct().singleOrNull(),
                routes = routes,
                stops = stops,
                shortLabel = if (stops == null) routes else "${stops.uppercaseFirst()} · ${routes.lowercaseFirst()}",
            )
        }

    /** True when [other] has the same choices for a ride with the same start, whichever of them match best. */
    fun looksLike(other: VehicleQuestion): Boolean =
        rideStartedAtEpochMillis == other.rideStartedAtEpochMillis && choiceIds() == other.choiceIds()

    /**
     * True when this question was about the same ride as [other], although its start or its vehicles can
     * have changed since.
     *
     * @param inJourney the **Ongoing Journey** that asks [other]. Its rides tell whether this question was
     * about one that has become clear, and not about the next ride.
     */
    fun isAbout(other: VehicleQuestion, inJourney: OngoingJourney): Boolean {
        val asked = ride.vehicleIds
        return other.ride.vehicleIds.any(asked::contains) &&
            inJourney.rides.askedAbout(rideStartedAtEpochMillis, asked) == other.ride
    }

    /** What to answer when the player picks [option]. */
    internal fun choiceOf(option: Ride): VehicleChoice.Vehicles =
        VehicleChoice.Vehicles(ridesOf(option).mapNotNull { it.vehicle?.id })

    /** Every ride behind the choice [option]. They count the same **Transit Locations**. */
    private fun ridesOf(option: Ride): List<Ride> =
        ride.options.filter { it.transitLocationIds == option.transitLocationIds }

    private fun choiceIds(): Set<Set<LiveVehicleId>> = choices().map(VehicleOption::id).toSet()

    private fun routesOf(option: Ride): String {
        val rides = ridesOf(option).distinctBy(Ride::vehicleLabel).sortedWith(byRoute)
        val isOneMode = rides.distinctBy(Ride::mode).size == 1
        val names = rides.mapIndexed { index, ride ->
            val routeName = ride.vehicle?.routeName.orEmpty().trim()
            when {
                index == 0 -> ride.vehicleLabel()
                isOneMode && routeName.isNotEmpty() -> routeName
                else -> ride.vehicleLabel().lowercaseFirst()
            }
        }
        return if (names.size == 1) names.single() else "${names.dropLast(1).joinToString()} or ${names.last()}"
    }

    /** Null when no other choice has the same route. */
    private fun stopsThatTellApart(option: Ride): String? {
        val rides = ridesOf(option)
        val routes = rides.map(Ride::vehicleLabel)
        val withSameRoute = (ride.options - rides.toSet()).filter { it.vehicleLabel() in routes }
        val lastStop = option.exitStop.stop.location.name
        return when {
            withSameRoute.isEmpty() -> null
            withSameRoute.none { it.exitStop.stop.location.name == lastStop } -> "to $lastStop"
            else -> "from ${option.boardingStop.stop.location.name} to $lastStop"
        }
    }
}

/**
 * One button of a [VehicleQuestion].
 *
 * @property choice what to answer when the player picks it.
 * @property route the route behind the choice, or null when there are several.
 * @property routes names every route behind the choice, such as "Tram 4 or 7" or "Bus 20 or tram 4".
 * @property stops what tells it apart from another choice with the same route: the last stop, such as "to
 * Katajanokka", and also the first one when the last stop is the same too. Null when no other one has it.
 * @property shortLabel [stops] before [routes], because a small button cuts off the end.
 */
data class VehicleOption(
    val choice: VehicleChoice.Vehicles,
    val route: VehicleRoute?,
    val routes: String,
    val stops: String?,
    val shortLabel: String,
) {
    /** Stays the same while the same vehicles are behind the choice, whichever of them matches best. */
    val id: Set<LiveVehicleId> = choice.vehicleIds.toSet()
}

/** Never changes for the same vehicles, unlike the order of the match. */
private val byRoute: Comparator<Ride> = compareBy(
    { it.mode },
    { ride -> ride.vehicle?.routeName.orEmpty().takeWhile(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE },
    { it.vehicle?.routeName },
    { it.vehicle?.id?.operatorId },
    { it.vehicle?.id?.vehicleNumber },
)

private fun Ride.vehicleLabel(): String = formatVehicleLabel(vehicle?.mode, vehicle?.routeName)

private val RideVehicle.route: VehicleRoute get() = VehicleRoute(mode, routeName.trim())
