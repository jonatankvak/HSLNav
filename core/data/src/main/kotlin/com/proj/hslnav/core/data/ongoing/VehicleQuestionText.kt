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

/**
 * Readable label for a [VehicleQuestion] button that names every route behind the choice, such as
 * "Tram 4 or 7" or "Tram 4 or bus 20". Adds the destination when another choice has the same route.
 */
fun VehicleQuestion.optionLabel(option: Ride): String {
    val rides = ridesOf(option).distinctBy(Ride::vehicleLabel)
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

    val otherLabels = (ride.options - ridesOf(option).toSet()).map(Ride::vehicleLabel)
    val isAlsoElsewhere = rides.any { it.vehicleLabel() in otherLabels }
    return if (isAlsoElsewhere) "$label · to ${option.exitStop.stop.location.name}" else label
}

private fun Ride.vehicleLabel(): String = formatVehicleLabel(vehicle?.mode, vehicle?.routeName)

private fun String.lowercaseFirst(): String = replaceFirstChar { it.lowercase(Locale.ROOT) }
