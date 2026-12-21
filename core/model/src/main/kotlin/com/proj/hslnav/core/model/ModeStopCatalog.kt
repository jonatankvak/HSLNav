package com.proj.hslnav.core.model

enum class TrackedMode(val transitMode: TransitMode) {
    METRO(TransitMode.METRO),
    FERRY(TransitMode.FERRY),
    COMMUTER_RAIL(TransitMode.COMMUTER_RAIL),
    TRAM(TransitMode.TRAM),
}

enum class ModeStopCatalogSource {
    REMOTE,
    CACHE,
    OFFLINE_FALLBACK,
}

data class ModeStopCatalog(
    val mode: TrackedMode,
    val locations: List<TransitLocation>,
    val updatedAtEpochMillis: Long,
    val source: ModeStopCatalogSource,
)

data class ModeStopCatalogProgress(
    val mode: TrackedMode,
    val discoveredCount: Int,
    val totalCount: Int,
) {
    init {
        require(discoveredCount >= 0) { "Discovered count must be non-negative." }
        require(totalCount >= 0) { "Total count must be non-negative." }
        require(discoveredCount <= totalCount) { "Discovered count must not exceed total count." }
    }

    val completionFraction: Float
        get() = if (totalCount == 0) 0f else (discoveredCount.toFloat() / totalCount).coerceIn(0f, 1f)
}
