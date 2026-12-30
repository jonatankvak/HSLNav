package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.Ride
import java.util.Locale

/** Never changes for the same vehicles, unlike the order of the match. */
private val byRoute: Comparator<Ride> = compareBy(
    { it.mode },
    { ride -> ride.vehicle?.routeName.orEmpty().takeWhile(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE },
    { it.vehicle?.routeName },
    { it.vehicle?.id?.operatorId },
    { it.vehicle?.id?.vehicleNumber },
)

/** The best [count] choices, in an order that does not change while the player reaches for one. */
fun VehicleQuestion.optionsToShow(count: Int = options.size): List<Ride> =
    options.take(count).sortedWith(compareBy(byRoute) { option -> ridesOf(option).minWith(byRoute) })

fun VehicleQuestion.promptTitle(): String {
    val labels = ride.options.sortedWith(byRoute).map(Ride::vehicleLabel).distinct()
    val hasOneRoutePerChoice = options.all { option -> ridesOf(option).distinctBy(Ride::vehicleLabel).size == 1 }
    return when {
        labels.size == 1 -> "Were you on ${labels.single().lowercaseFirst()}?"
        labels.size == 2 && hasOneRoutePerChoice -> "${labels[0]} or ${labels[1].lowercaseFirst()}?"
        else -> "Which vehicle were you on?"
    }
}

/**
 * Readable label for a [VehicleQuestion] button that names every route behind the choice, such as
 * "Tram 4 or 7" or "Bus 20 or tram 4". When another choice has the same route, it adds the last stop,
 * and also the first one when the last stop is the same too.
 */
fun VehicleQuestion.optionLabel(option: Ride): String =
    listOfNotNull(routesOf(option), stopsThatTellApart(option)).joinToString(" · ")

/** Like [optionLabel], but starts with what tells the choices apart, because a small button cuts off the end. */
fun VehicleQuestion.shortOptionLabel(option: Ride): String {
    val stops = stopsThatTellApart(option)
    val routes = routesOf(option)
    return if (stops == null) routes else "${stops.uppercaseFirst()} · ${routes.lowercaseFirst()}"
}

private fun VehicleQuestion.routesOf(option: Ride): String {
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
private fun VehicleQuestion.stopsThatTellApart(option: Ride): String? {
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

private fun Ride.vehicleLabel(): String = formatVehicleLabel(vehicle?.mode, vehicle?.routeName)

private fun String.lowercaseFirst(): String = replaceFirstChar { it.lowercase(Locale.ROOT) }

private fun String.uppercaseFirst(): String = replaceFirstChar { it.uppercase(Locale.ROOT) }
