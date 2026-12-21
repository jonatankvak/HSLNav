package com.proj.hslnav.core.database.cache

data class NearbyTransitCacheKey(
    val bucketLatE4: Int,
    val bucketLonE4: Int,
    val radiusMeters: Int,
) {
    val storageKey: String
        get() = "$bucketLatE4:$bucketLonE4:$radiusMeters"
}

data class CachedNearbyTransitStation(
    val locationId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val modes: Set<String>,
)

data class CachedNearbyTransitItem(
    val locationId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: String,
    val modes: Set<String>,
    val walkingDistanceMeters: Int,
    val parentStation: CachedNearbyTransitStation? = null,
)

data class CachedNearbyTransitBucket(
    val key: NearbyTransitCacheKey,
    val fetchedAtEpochMillis: Long,
    val lastAccessedAtEpochMillis: Long,
    val items: List<CachedNearbyTransitItem>,
)
