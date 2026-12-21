package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.designsystem.HslNavModeTone
import com.proj.hslnav.core.model.TransitMode

internal fun TransitMode.displayLabel(): String = when (this) {
    TransitMode.METRO -> "Metro"
    TransitMode.TRAM -> "Tram"
    TransitMode.BUS -> "Bus"
    TransitMode.COMMUTER_RAIL -> "Rail"
    TransitMode.FERRY -> "Ferry"
    TransitMode.OTHER -> "Other"
}

internal fun TransitMode.toModeTone(): HslNavModeTone = when (this) {
    TransitMode.METRO -> HslNavModeTone.Metro
    TransitMode.TRAM -> HslNavModeTone.Tram
    TransitMode.BUS -> HslNavModeTone.Bus
    TransitMode.COMMUTER_RAIL -> HslNavModeTone.Rail
    TransitMode.FERRY -> HslNavModeTone.Ferry
    TransitMode.OTHER -> HslNavModeTone.Default
}

internal fun TransitMode.badgeShortCode(): String = when (this) {
    TransitMode.METRO -> "M"
    TransitMode.TRAM -> "T"
    TransitMode.BUS -> "B"
    TransitMode.COMMUTER_RAIL -> "R"
    TransitMode.FERRY -> "F"
    TransitMode.OTHER -> "H"
}
