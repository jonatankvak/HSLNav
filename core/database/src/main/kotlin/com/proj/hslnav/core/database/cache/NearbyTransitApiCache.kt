package com.proj.hslnav.core.database.cache

interface NearbyTransitApiCache {
    suspend fun getBucket(
        key: NearbyTransitCacheKey,
        minFetchedAtEpochMillis: Long,
        accessedAtEpochMillis: Long,
    ): CachedNearbyTransitBucket?

    /** Fetching a bucket also counts as accessing it. */
    suspend fun putBucket(
        bucket: CachedNearbyTransitBucket,
        minFetchedAtEpochMillis: Long,
        maxBuckets: Int,
    )

    suspend fun pruneExpired(minFetchedAtEpochMillis: Long)
}
