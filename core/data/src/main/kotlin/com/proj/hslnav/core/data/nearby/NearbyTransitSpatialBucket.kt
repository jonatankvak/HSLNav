package com.proj.hslnav.core.data.nearby

import com.proj.hslnav.core.database.cache.NearbyTransitCacheKey
import kotlin.math.roundToInt

private const val LATITUDE_STEP_DEGREES = 0.0005
private const val LONGITUDE_STEP_DEGREES = 0.001
private const val LATITUDE_STEP_E4 = 5
private const val LONGITUDE_STEP_E4 = 10
private const val SCALE_E4 = 10_000.0
private const val MIN_LAT_E4 = -900_000
private const val MAX_LAT_E4 = 900_000
private const val MIN_LON_E4 = -1_800_000
private const val MAX_LON_E4 = 1_800_000

/**
 * Deterministic ~55m spatial bucket (`0.0005°` lat × `0.001°` lon at Helsinki's `60.17°N`)
 * used to key nearby-transit API cache entries and snap outgoing Digitransit queries.
 */
internal data class NearbyTransitSpatialBucket(
    val bucketLatE4: Int,
    val bucketLonE4: Int,
) {
    val snappedLatitude: Double
        get() = bucketLatE4 / SCALE_E4

    val snappedLongitude: Double
        get() = bucketLonE4 / SCALE_E4

    fun cacheKey(radiusMeters: Int): NearbyTransitCacheKey = NearbyTransitCacheKey(
        bucketLatE4 = bucketLatE4,
        bucketLonE4 = bucketLonE4,
        radiusMeters = radiusMeters,
    )
}

internal fun snapToNearbyTransitBucket(
    latitude: Double,
    longitude: Double,
): NearbyTransitSpatialBucket {
    val bucketLatE4 = ((latitude / LATITUDE_STEP_DEGREES).roundToInt() * LATITUDE_STEP_E4)
        .coerceIn(MIN_LAT_E4, MAX_LAT_E4)
    val bucketLonE4 = ((longitude / LONGITUDE_STEP_DEGREES).roundToInt() * LONGITUDE_STEP_E4)
        .coerceIn(MIN_LON_E4, MAX_LON_E4)
    return NearbyTransitSpatialBucket(
        bucketLatE4 = bucketLatE4,
        bucketLonE4 = bucketLonE4,
    )
}
