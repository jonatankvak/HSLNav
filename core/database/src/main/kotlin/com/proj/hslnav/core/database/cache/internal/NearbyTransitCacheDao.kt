package com.proj.hslnav.core.database.cache.internal

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
internal interface NearbyTransitCacheDao {
    @Transaction
    @Query("SELECT * FROM nearby_transit_cache_buckets WHERE bucketKey = :bucketKey")
    suspend fun getBucketWithItems(bucketKey: String): NearbyTransitCacheBucketWithItems?

    @Query(
        "UPDATE nearby_transit_cache_buckets " +
            "SET lastAccessedAtEpochMillis = :accessedAtEpochMillis " +
            "WHERE bucketKey = :bucketKey",
    )
    suspend fun touchBucket(
        bucketKey: String,
        accessedAtEpochMillis: Long,
    )

    @Query("DELETE FROM nearby_transit_cache_buckets WHERE bucketKey = :bucketKey")
    suspend fun deleteBucket(bucketKey: String)

    @Query("DELETE FROM nearby_transit_cache_buckets WHERE fetchedAtEpochMillis < :minFetchedAtEpochMillis")
    suspend fun deleteExpiredBuckets(minFetchedAtEpochMillis: Long)

    @Query(
        "DELETE FROM nearby_transit_cache_buckets WHERE bucketKey NOT IN (" +
            "SELECT bucketKey FROM nearby_transit_cache_buckets " +
            "ORDER BY lastAccessedAtEpochMillis DESC, fetchedAtEpochMillis DESC, bucketKey ASC " +
            "LIMIT :maxBuckets)",
    )
    suspend fun trimToMaxBuckets(maxBuckets: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBucket(bucket: NearbyTransitCacheBucketEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<NearbyTransitCacheItemEntity>)

    @Transaction
    suspend fun replaceAndPrune(
        bucket: NearbyTransitCacheBucketEntity,
        items: List<NearbyTransitCacheItemEntity>,
        minFetchedAtEpochMillis: Long,
        maxBuckets: Int,
    ) {
        deleteBucket(bucket.bucketKey)
        insertBucket(bucket)
        if (items.isNotEmpty()) {
            insertItems(items)
        }
        deleteExpiredBuckets(minFetchedAtEpochMillis)
        trimToMaxBuckets(maxBuckets)
    }
}
