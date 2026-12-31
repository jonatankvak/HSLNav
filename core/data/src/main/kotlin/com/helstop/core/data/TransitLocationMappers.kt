package com.helstop.core.data

import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode

internal fun String.toTransitLocationKind(): TransitLocationKind = when (this) {
    TransitLocationKind.STATION.name -> TransitLocationKind.STATION
    else -> TransitLocationKind.STOP
}

internal fun String.toTransitModeOrNull(): TransitMode? =
    TransitMode.entries.firstOrNull { it.name == this }
