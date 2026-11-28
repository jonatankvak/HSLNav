package com.proj.hslnav.core.model

enum class CatalogMode(val transitMode: TransitMode) {
    METRO(TransitMode.METRO),
    FERRY(TransitMode.FERRY),
    COMMUTER_RAIL(TransitMode.TRAIN),
    TRAM(TransitMode.TRAM),
}

enum class ModeCatalogSource {
    REMOTE,
    CACHE,
    OFFLINE_FALLBACK,
}

data class ModeCatalog(
    val mode: CatalogMode,
    val locations: List<TransitLocation>,
    val updatedAtEpochMillis: Long,
    val source: ModeCatalogSource,
)

data class ModeCatalogProgress(
    val mode: CatalogMode,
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
