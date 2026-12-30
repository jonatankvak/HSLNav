package com.proj.hslnav.core.data

import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

internal fun String.toTransitLocationKind(): TransitLocationKind = when (this) {
    TransitLocationKind.STATION.name -> TransitLocationKind.STATION
    else -> TransitLocationKind.STOP
}

internal fun String.toTransitModeOrNull(): TransitMode? =
    TransitMode.entries.firstOrNull { it.name == this }
