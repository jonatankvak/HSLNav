package com.proj.hslnav.core.model

data class TransitLocation(
    val id: String,
    val name: String,
    val position: GeoPoint,
    val kind: TransitLocationKind,
    val modes: Set<TransitMode>,
)

/**
 * Result of **Station Grouping**: a single [TransitLocation] representing either a **Station**
 * (collapsing its grouped child **Stops**) or a standalone **Stop**, alongside its source items.
 */
data class GroupedTransitLocation<T>(
    val location: TransitLocation,
    val sourceItems: List<T>,
)

enum class TransitLocationKind {
    STOP,
    STATION,
}

enum class TransitMode {
    BUS,
    TRAM,
    METRO,
    COMMUTER_RAIL,
    FERRY,
    OTHER,
}

/**
 * Transit-hierarchy precedence from `DESIGN.md` §5 for multi-mode stations and stops:
 * Metro -> Commuter Rail -> Ferry -> Tram -> Bus -> Other.
 */
val TransitModePrecedenceOrder: List<TransitMode> = listOf(
    TransitMode.METRO,
    TransitMode.COMMUTER_RAIL,
    TransitMode.FERRY,
    TransitMode.TRAM,
    TransitMode.BUS,
    TransitMode.OTHER,
)

fun Set<TransitMode>.dominantTransitMode(): TransitMode =
    TransitModePrecedenceOrder.firstOrNull { it in this } ?: TransitMode.OTHER
