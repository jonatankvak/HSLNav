package com.proj.hslnav.core.database.cache.internal

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "nearby_transit_cache_buckets",
    indices = [
        Index(value = ["fetchedAtEpochMillis"]),
        Index(value = ["lastAccessedAtEpochMillis"]),
    ],
)
internal data class NearbyTransitCacheBucketEntity(
    @PrimaryKey val bucketKey: String,
    val bucketLatE4: Int,
    val bucketLonE4: Int,
    val radiusMeters: Int,
    val fetchedAtEpochMillis: Long,
    val lastAccessedAtEpochMillis: Long,
)

@Entity(
    tableName = "nearby_transit_cache_items",
    foreignKeys = [
        ForeignKey(
            entity = NearbyTransitCacheBucketEntity::class,
            parentColumns = ["bucketKey"],
            childColumns = ["bucketKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["bucketKey"])],
)
internal data class NearbyTransitCacheItemEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val bucketKey: String,
    val sequenceIndex: Int,
    val locationId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: String,
    val modesCsv: String,
    val walkingDistanceMeters: Int,
    val parentStationId: String?,
    val parentStationName: String?,
    val parentStationLatitude: Double?,
    val parentStationLongitude: Double?,
    val parentStationModesCsv: String,
)

internal data class NearbyTransitCacheBucketWithItems(
    @Embedded val bucket: NearbyTransitCacheBucketEntity,
    @Relation(
        parentColumn = "bucketKey",
        entityColumn = "bucketKey",
    )
    val items: List<NearbyTransitCacheItemEntity>,
)
