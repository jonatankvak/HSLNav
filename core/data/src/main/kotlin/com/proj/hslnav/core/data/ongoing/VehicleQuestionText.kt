package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.Ride
import java.util.Locale

fun VehicleQuestion.promptTitle(): String {
    val labels = ride.options.map(Ride::vehicleLabel).distinct()
    val hasOneRoutePerChoice = options.all { option -> ridesOf(option).distinctBy(Ride::vehicleLabel).size == 1 }
    return when {
        labels.size == 1 -> "Were you on ${labels.single().lowercaseFirst()}?"
        labels.size == 2 && hasOneRoutePerChoice -> "${labels[0]} or ${labels[1].lowercaseFirst()}?"
        else -> "Which vehicle were you on?"
    }
}

/** In a fixed order, so that a label does not change when another vehicle becomes the best match. */
private val byRoute: Comparator<Ride> = compareBy(
    { it.mode },
    { ride -> ride.vehicle?.routeName.orEmpty().takeWhile(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE },
    { it.vehicle?.routeName },
)

/**
 * Readable label for a [VehicleQuestion] button that names every route behind the choice, such as
 * "Tram 4 or 7" or "Bus 20 or tram 4". When another choice has the same route, it adds the last stop,
 * and also the first one when the last stop is the same too.
 */
fun VehicleQuestion.optionLabel(option: Ride): String {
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
    val label = if (names.size == 1) names.single() else "${names.dropLast(1).joinToString()} or ${names.last()}"

    val routes = rides.map(Ride::vehicleLabel)
    val withSameRoute = (ride.options - ridesOf(option).toSet()).filter { it.vehicleLabel() in routes }
    val lastStop = option.exitStop.stop.location.name
    return when {
        withSameRoute.isEmpty() -> label
        withSameRoute.none { it.exitStop.stop.location.name == lastStop } -> "$label · to $lastStop"
        else -> "$label · from ${option.boardingStop.stop.location.name} to $lastStop"
    }
}

private fun Ride.vehicleLabel(): String = formatVehicleLabel(vehicle?.mode, vehicle?.routeName)

private fun String.lowercaseFirst(): String = replaceFirstChar { it.lowercase(Locale.ROOT) }
