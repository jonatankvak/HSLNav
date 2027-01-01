package com.helstop.feature.journey

import com.helstop.core.designsystem.compactLabel
import com.helstop.core.model.JourneyRide
import com.helstop.core.model.TransitMode

/**
 * What a **Journey** knows about the vehicle of one of its rides.
 *
 * @property mode null when the vehicles it could have been have different modes.
 * @property routeName null when the player was not sure which vehicle it was.
 */
data class JourneyRideLabel(val mode: TransitMode?, val routeName: String?) {
    /** *Metro M1*, *Tram, not sure which*, or *Vehicle not known*. */
    val name: String
        get() {
            val modeName = when (mode) {
                null -> return "Vehicle not known"
                TransitMode.OTHER -> "Vehicle"
                else -> mode.compactLabel
            }
            return if (routeName == null) "$modeName, not sure which" else "$modeName $routeName"
        }
}

/** The rides for a screen reader: *Metro M1, Tram 3*. Empty when there are none. */
internal fun List<JourneyRideLabel>.spokenText(): String =
    (if (all { it.mode == null }) distinct() else this).joinToString(transform = JourneyRideLabel::name)

internal fun JourneyRide.toLabel() = JourneyRideLabel(
    mode = mode,
    routeName = vehicle?.routeName?.ifBlank { null },
)
