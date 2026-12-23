package com.proj.hslnav.core.network

import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode

internal fun TransitMode?.toNetworkMode(): NetworkTransitMode = when (this) {
    TransitMode.BUS -> NetworkTransitMode.BUS
    TransitMode.TRAM -> NetworkTransitMode.TRAM
    TransitMode.SUBWAY -> NetworkTransitMode.METRO
    TransitMode.RAIL -> NetworkTransitMode.COMMUTER_RAIL
    TransitMode.FERRY -> NetworkTransitMode.FERRY
    else -> NetworkTransitMode.OTHER
}
