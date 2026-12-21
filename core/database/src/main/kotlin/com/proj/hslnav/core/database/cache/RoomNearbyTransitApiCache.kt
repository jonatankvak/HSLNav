package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.HslNavDatabaseProvider
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheBucketEntity
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheBucketWithItems
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheDao
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheItemEntity
import com.proj.hslnav.core.database.internal.decodeModesCsv
import com.proj.hslnav.core.database.internal.encodeModesCsv
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomNearbyTransitApiCache internal constructor(
    private val nearbyTransitCacheDao: NearbyTransitCacheDao,
) : NearbyTransitApiCache {
    @Inject
    constructor(databaseProvider: HslNavDatabaseProvider) : this(databaseProvider.nearbyTransitCacheDao())

    override suspend fun getBucket(
        key: NearbyTransitCacheKey,
        minFetchedAtEpochMillis: Long,
        accessedAtEpochMillis: Long,
    ): CachedNearbyTransitBucket? {
        val existing = nearbyTransitCacheDao.getBucketWithItems(key.storageKey)
        return when {
            existing == null -> null
            existing.bucket.fetchedAtEpochMillis < minFetchedAtEpochMillis -> {
                nearbyTransitCacheDao.deleteBucket(key.storageKey)
                null
            }
            else -> {
                nearbyTransitCacheDao.touchBucket(key.storageKey, accessedAtEpochMillis)
                existing.toCachedBucket(accessedAtEpochMillis)
            }
        }
    }

    override suspend fun putBucket(
        bucket: CachedNearbyTransitBucket,
        minFetchedAtEpochMillis: Long,
        maxBuckets: Int,
    ) {
        val bucketKey = bucket.key.storageKey
        val bucketEntity = NearbyTransitCacheBucketEntity(
            bucketKey = bucketKey,
            bucketLatE4 = bucket.key.bucketLatE4,
            bucketLonE4 = bucket.key.bucketLonE4,
            radiusMeters = bucket.key.radiusMeters,
            fetchedAtEpochMillis = bucket.fetchedAtEpochMillis,
            lastAccessedAtEpochMillis = bucket.lastAccessedAtEpochMillis,
        )
        val itemEntities = bucket.items.mapIndexed { index, item ->
            item.toEntity(bucketKey = bucketKey, sequenceIndex = index)
        }
        nearbyTransitCacheDao.replaceAndPrune(
            bucket = bucketEntity,
            items = itemEntities,
            minFetchedAtEpochMillis = minFetchedAtEpochMillis,
            maxBuckets = maxBuckets.coerceAtLeast(1),
        )
    }

    override suspend fun pruneExpired(minFetchedAtEpochMillis: Long) {
        nearbyTransitCacheDao.deleteExpiredBuckets(minFetchedAtEpochMillis)
    }
}

private fun CachedNearbyTransitItem.toEntity(
    bucketKey: String,
    sequenceIndex: Int,
): NearbyTransitCacheItemEntity = NearbyTransitCacheItemEntity(
    bucketKey = bucketKey,
    sequenceIndex = sequenceIndex,
    locationId = locationId,
    name = name,
    latitude = latitude,
    longitude = longitude,
    kind = kind,
    modesCsv = modes.encodeModesCsv(),
    walkingDistanceMeters = walkingDistanceMeters,
    parentStationId = parentStation?.locationId,
    parentStationName = parentStation?.name,
    parentStationLatitude = parentStation?.latitude,
    parentStationLongitude = parentStation?.longitude,
    parentStationModesCsv = parentStation?.modes.orEmpty().encodeModesCsv(),
)

private fun NearbyTransitCacheBucketWithItems.toCachedBucket(
    accessedAtEpochMillis: Long,
): CachedNearbyTransitBucket = CachedNearbyTransitBucket(
    key = NearbyTransitCacheKey(
        bucketLatE4 = bucket.bucketLatE4,
        bucketLonE4 = bucket.bucketLonE4,
        radiusMeters = bucket.radiusMeters,
    ),
    fetchedAtEpochMillis = bucket.fetchedAtEpochMillis,
    lastAccessedAtEpochMillis = accessedAtEpochMillis,
    items = items
        .sortedBy(NearbyTransitCacheItemEntity::sequenceIndex)
        .map(NearbyTransitCacheItemEntity::toCachedItem),
)

private fun NearbyTransitCacheItemEntity.toCachedItem(): CachedNearbyTransitItem =
    CachedNearbyTransitItem(
        locationId = locationId,
        name = name,
        latitude = latitude,
        longitude = longitude,
        kind = kind,
        modes = modesCsv.decodeModesCsv(),
        walkingDistanceMeters = walkingDistanceMeters,
        parentStation = toCachedParentStation(),
    )

private fun NearbyTransitCacheItemEntity.toCachedParentStation(): CachedNearbyTransitStation? {
    val id = parentStationId
    val stationName = parentStationName
    val lat = parentStationLatitude
    val lon = parentStationLongitude
    val hasIdentity = id != null && stationName != null
    val hasCoords = lat != null && lon != null
    return if (hasIdentity && hasCoords) {
        CachedNearbyTransitStation(
            locationId = id,
            name = stationName,
            latitude = lat,
            longitude = lon,
            modes = parentStationModesCsv.decodeModesCsv(),
        )
    } else {
        null
    }
}
