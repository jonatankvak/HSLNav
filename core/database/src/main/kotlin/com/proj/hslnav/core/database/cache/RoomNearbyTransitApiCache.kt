package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheBucketEntity
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheBucketWithItems
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheDao
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheItemEntity
import com.proj.hslnav.core.database.internal.decodeModesCsv
import com.proj.hslnav.core.database.internal.encodeModesCsv
import com.proj.hslnav.core.database.internal.parentStationOrNull
import com.proj.hslnav.core.database.internal.toTransitLocationKind
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitMode
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomNearbyTransitApiCache @Inject internal constructor(
    private val nearbyTransitCacheDao: NearbyTransitCacheDao,
) : NearbyTransitApiCache {
    override suspend fun getBucket(
        key: NearbyTransitCacheKey,
        minFetchedAtEpochMillis: Long,
        accessedAtEpochMillis: Long,
    ): CachedNearbyTransitBucket? = nearbyTransitCacheDao
        .getOrEvictExpiredBucket(
            bucketKey = key.storageKey,
            minFetchedAtEpochMillis = minFetchedAtEpochMillis,
            accessedAtEpochMillis = accessedAtEpochMillis,
        )
        ?.toCachedBucket()

    override suspend fun putBucket(
        bucket: CachedNearbyTransitBucket,
        minFetchedAtEpochMillis: Long,
        maxBuckets: Int,
    ) {
        val bucketKey = bucket.key.storageKey
        nearbyTransitCacheDao.replaceAndPrune(
            bucket = NearbyTransitCacheBucketEntity(
                bucketKey = bucketKey,
                bucketLatE4 = bucket.key.bucketLatE4,
                bucketLonE4 = bucket.key.bucketLonE4,
                radiusMeters = bucket.key.radiusMeters,
                fetchedAtEpochMillis = bucket.fetchedAtEpochMillis,
                lastAccessedAtEpochMillis = bucket.fetchedAtEpochMillis,
            ),
            items = bucket.items.mapIndexed { index, item ->
                item.toEntity(bucketKey = bucketKey, sequenceIndex = index)
            },
            minFetchedAtEpochMillis = minFetchedAtEpochMillis,
            maxBuckets = maxBuckets.coerceAtLeast(1),
        )
    }

    override suspend fun pruneExpired(minFetchedAtEpochMillis: Long) {
        nearbyTransitCacheDao.deleteExpiredBuckets(minFetchedAtEpochMillis)
    }
}

private fun NearbyTransitItem.toEntity(
    bucketKey: String,
    sequenceIndex: Int,
): NearbyTransitCacheItemEntity = NearbyTransitCacheItemEntity(
    bucketKey = bucketKey,
    sequenceIndex = sequenceIndex,
    locationId = location.id,
    name = location.name,
    latitude = location.position.latitude,
    longitude = location.position.longitude,
    kind = location.kind.name,
    modesCsv = location.modes.encodeModesCsv(),
    walkingDistanceMeters = walkingDistanceMeters,
    parentStationId = parentStation?.id,
    parentStationName = parentStation?.name,
    parentStationLatitude = parentStation?.position?.latitude,
    parentStationLongitude = parentStation?.position?.longitude,
    parentStationModesCsv = parentStation?.modes.orEmpty().encodeModesCsv(),
)

private fun NearbyTransitCacheBucketWithItems.toCachedBucket() = CachedNearbyTransitBucket(
    key = NearbyTransitCacheKey(
        bucketLatE4 = bucket.bucketLatE4,
        bucketLonE4 = bucket.bucketLonE4,
        radiusMeters = bucket.radiusMeters,
    ),
    fetchedAtEpochMillis = bucket.fetchedAtEpochMillis,
    items = items
        .sortedBy(NearbyTransitCacheItemEntity::sequenceIndex)
        .map(NearbyTransitCacheItemEntity::toDomain),
)

private fun NearbyTransitCacheItemEntity.toDomain() = NearbyTransitItem(
    location = TransitLocation(
        id = locationId,
        name = name,
        position = GeoPoint(latitude, longitude),
        kind = kind.toTransitLocationKind(),
        modes = modesCsv.decodeModesCsv().ifEmpty { setOf(TransitMode.OTHER) },
    ),
    walkingDistanceMeters = walkingDistanceMeters,
    parentStation = parentStationOrNull(
        id = parentStationId,
        name = parentStationName,
        latitude = parentStationLatitude,
        longitude = parentStationLongitude,
        modes = parentStationModesCsv.decodeModesCsv(),
    ),
)
