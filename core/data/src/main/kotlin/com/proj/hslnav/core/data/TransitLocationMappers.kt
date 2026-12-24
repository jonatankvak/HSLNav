package com.proj.hslnav.core.data

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode

internal fun NetworkTransitLocation.toDomain(): TransitLocation = TransitLocation(
    id = id,
    name = name,
    position = GeoPoint(latitude = latitude, longitude = longitude),
    kind = when (kind) {
        NetworkTransitLocationKind.STOP -> TransitLocationKind.STOP
        NetworkTransitLocationKind.STATION -> TransitLocationKind.STATION
    },
    modes = modes.mapTo(linkedSetOf(), NetworkTransitMode::toDomain),
)

internal fun NetworkTransitMode.toDomain(): TransitMode = when (this) {
    NetworkTransitMode.BUS -> TransitMode.BUS
    NetworkTransitMode.TRAM -> TransitMode.TRAM
    NetworkTransitMode.METRO -> TransitMode.METRO
    NetworkTransitMode.COMMUTER_RAIL -> TransitMode.COMMUTER_RAIL
    NetworkTransitMode.FERRY -> TransitMode.FERRY
    NetworkTransitMode.OTHER -> TransitMode.OTHER
}

internal fun String.toTransitLocationKind(): TransitLocationKind = when (this) {
    TransitLocationKind.STATION.name -> TransitLocationKind.STATION
    else -> TransitLocationKind.STOP
}

internal fun String.toTransitModeOrNull(): TransitMode? =
    TransitMode.entries.firstOrNull { it.name == this }
