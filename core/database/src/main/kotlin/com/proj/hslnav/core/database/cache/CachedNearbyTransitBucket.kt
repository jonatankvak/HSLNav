package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.model.NearbyTransitItem

data class NearbyTransitCacheKey(
    val bucketLatE4: Int,
    val bucketLonE4: Int,
    val radiusMeters: Int,
) {
    val storageKey: String
        get() = "$bucketLatE4:$bucketLonE4:$radiusMeters"
}

/** One **Remote Source** response in the nearby transit **API Cache**. */
data class CachedNearbyTransitBucket(
    val key: NearbyTransitCacheKey,
    val fetchedAtEpochMillis: Long,
    val items: List<NearbyTransitItem>,
)
