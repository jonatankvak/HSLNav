package com.proj.hslnav.core.network

import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode as GraphQlTransitMode

internal fun GraphQlTransitMode?.toTransitMode(): TransitMode = when (this) {
    GraphQlTransitMode.BUS -> TransitMode.BUS
    GraphQlTransitMode.TRAM -> TransitMode.TRAM
    GraphQlTransitMode.SUBWAY -> TransitMode.METRO
    GraphQlTransitMode.RAIL -> TransitMode.COMMUTER_RAIL
    GraphQlTransitMode.FERRY -> TransitMode.FERRY
    else -> TransitMode.OTHER
}
