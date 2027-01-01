package com.helstop.core.maps

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.helstop.core.model.TransitLocationKind

/** Widths of the three lines of a **Journey** trail, drawn on top of each other (`DESIGN.md` §5). */
internal object TrailStyle {
    val InkCasingWidth = 8.dp
    val CasingWidth = 6.dp
    val CoreWidth = 4.dp
}

/**
 * Sizes of a **Transit Location** in Journey Details, where a new **Discovery** is larger (`DESIGN.md`
 * §7.5). The outline is drawn outside the radius, as MapLibre does.
 */
internal object JourneyStopStyle {
    val KnownRadius = 4.5.dp
    val NewRadius = 7.dp
    val OutlineWidth = 2.dp
}

/**
 * Sizes of a discovered **Transit Location**, the same on every map. Outlines are drawn outside the
 * radius, as MapLibre does.
 */
internal enum class DiscoveredMarkerStyle(
    val haloRadius: Dp,
    val ringRadius: Dp,
    val coreRadius: Dp,
    val coreOutlineWidth: Dp,
    val pipRadius: Dp,
) {
    Stop(haloRadius = 12.dp, ringRadius = 7.5.dp, coreRadius = 5.dp, coreOutlineWidth = 0.dp, pipRadius = 0.dp),

    /** The larger double ring of a hub. */
    Station(
        haloRadius = 15.dp,
        ringRadius = 10.5.dp,
        coreRadius = 7.5.dp,
        coreOutlineWidth = 1.5.dp,
        pipRadius = 2.2.dp,
    ),
    ;

    companion object {
        val RingOutlineWidth = 1.5.dp
        const val HALO_OPACITY = 0.26f

        fun of(kind: TransitLocationKind) = when (kind) {
            TransitLocationKind.STOP -> Stop
            TransitLocationKind.STATION -> Station
        }
    }
}
