package com.proj.hslnav.core.model

data class TerritoryPolygon(
    val exteriorRing: List<GeoPoint>,
    val holes: List<List<GeoPoint>> = emptyList(),
) {
    init {
        require(exteriorRing.size >= 3) { "Territory polygon exterior ring must have at least 3 vertices." }
        holes.forEach { hole ->
            require(hole.size >= 3) { "Territory polygon hole ring must have at least 3 vertices." }
        }
    }
}

data class Territory(
    val id: String,
    val name: String,
    val description: String,
    val targetDiscoveryCount: Int,
    val claimDiscoveryCount: Int,
    val polygons: List<TerritoryPolygon>,
) {
    init {
        require(id.isNotBlank()) { "Territory ID must not be blank." }
        require(name.isNotBlank()) { "Territory name must not be blank." }
        require(targetDiscoveryCount > 0) { "Target discovery count must be positive." }
        require(claimDiscoveryCount >= targetDiscoveryCount) {
            "Claim discovery count must be at least target discovery count."
        }
        require(polygons.isNotEmpty()) { "Territory must define at least one polygon." }
    }
}

data class TerritoryProgress(
    val territory: Territory,
    val discoveredLocationIds: Set<String>,
    val discoveredCount: Int,
    val targetCount: Int,
    val claimCount: Int,
) {
    val isMilestoneReached: Boolean
        get() = discoveredCount >= targetCount

    val isClaimed: Boolean
        get() = discoveredCount >= claimCount

    val progressFraction: Float
        get() = if (claimCount == 0) 0f else (discoveredCount.toFloat() / claimCount).coerceIn(0f, 1f)
}
