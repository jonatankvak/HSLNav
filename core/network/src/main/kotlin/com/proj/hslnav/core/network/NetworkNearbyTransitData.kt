package com.proj.hslnav.core.network

data class NetworkNearbyTransitData(
    val items: List<NetworkNearbyTransitItem>,
)

data class NetworkNearbyTransitItem(
    val location: NetworkTransitLocation,
    val walkingDistanceMeters: Int,
    val parentStation: NetworkTransitLocation? = null,
)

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
    SUBWAY,
    RAIL,
    FERRY,
    OTHER,
}
