package com.proj.hslnav.core.model

data class TransitLocation(
    val id: String,
    val name: String,
    val position: GeoPoint,
    val kind: TransitLocationKind,
    val modes: Set<TransitMode>,
)

enum class TransitLocationKind {
    STOP,
    STATION,
}

enum class TransitMode {
    BUS,
    TRAM,
    METRO,
    TRAIN,
    FERRY,
    OTHER,
}
