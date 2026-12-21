package com.proj.hslnav.core.network

data class NetworkTransitLocation(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: NetworkTransitLocationKind,
    val modes: Set<NetworkTransitMode>,
)

enum class NetworkTransitLocationKind {
    STOP,
    STATION,
}

enum class NetworkTransitMode {
    BUS,
    TRAM,
    METRO,
    COMMUTER_RAIL,
    FERRY,
    OTHER,
}
