package com.proj.hslnav.feature.journey

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitMode

internal data class JourneyMapStop(
    val position: GeoPoint,
    val mode: TransitMode,
    val isKept: Boolean = true,
    val isNewDiscovery: Boolean = false,
)
