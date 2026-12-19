package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.designsystem.HslNavModeTone
import com.proj.hslnav.core.model.TransitMode

internal fun TransitMode.displayLabel(): String = when (this) {
    TransitMode.METRO -> "Metro"
    TransitMode.TRAM -> "Tram"
    TransitMode.BUS -> "Bus"
    TransitMode.TRAIN -> "Rail"
    TransitMode.FERRY -> "Ferry"
    TransitMode.OTHER -> "Other"
}

internal fun TransitMode.toModeTone(): HslNavModeTone = when (this) {
    TransitMode.METRO -> HslNavModeTone.Metro
    TransitMode.TRAM -> HslNavModeTone.Tram
    TransitMode.BUS -> HslNavModeTone.Bus
    TransitMode.TRAIN -> HslNavModeTone.Rail
    TransitMode.FERRY -> HslNavModeTone.Ferry
    TransitMode.OTHER -> HslNavModeTone.Default
}

internal fun Set<TransitMode>.dominantMode(): TransitMode =
    listOf(
        TransitMode.METRO,
        TransitMode.TRAIN,
        TransitMode.FERRY,
        TransitMode.TRAM,
        TransitMode.BUS,
    ).firstOrNull { it in this } ?: TransitMode.OTHER

internal fun TransitMode.badgeShortCode(): String = when (this) {
    TransitMode.METRO -> "M"
    TransitMode.TRAM -> "T"
    TransitMode.BUS -> "B"
    TransitMode.TRAIN -> "R"
    TransitMode.FERRY -> "F"
    TransitMode.OTHER -> "H"
}
