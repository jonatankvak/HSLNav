package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import java.util.Locale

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

    /** The question itself, such as "Tram 4 or tram 10?". */
    val title: String
        get() {
            val labels = ride.options.sortedWith(byRoute).map(Ride::vehicleLabel).distinct()
            val hasOneRoutePerChoice = options.all { ridesOf(it).distinctBy(Ride::vehicleLabel).size == 1 }
            return when {
                labels.size == 1 -> "Were you on ${labels.single().lowercaseFirst()}?"
                labels.size == 2 && hasOneRoutePerChoice -> "${labels[0]} or ${labels[1].lowercaseFirst()}?"
                else -> "Which vehicle were you on?"
            }
        }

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
                label = listOfNotNull(routes, stops).joinToString(" · "),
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
 * @property label names every route behind the choice, such as "Tram 4 or 7" or "Bus 20 or tram 4". When
 * another choice has the same route, it adds the last stop, and also the first one when the last stop is
 * the same too.
 * @property shortLabel like [label], but starts with what tells the choices apart, because a small button
 * cuts off the end.
 */
data class VehicleOption(
    val choice: VehicleChoice.Vehicles,
    val label: String,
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

private fun String.lowercaseFirst(): String = replaceFirstChar { it.lowercase(Locale.ROOT) }

private fun String.uppercaseFirst(): String = replaceFirstChar { it.uppercase(Locale.ROOT) }
