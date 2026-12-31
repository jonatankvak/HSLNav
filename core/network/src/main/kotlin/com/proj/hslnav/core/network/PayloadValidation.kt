package com.proj.hslnav.core.network

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType

/** Returns null when a coordinate is missing, not finite, or impossible. */
internal fun geoPointOrNull(latitude: Double?, longitude: Double?): GeoPoint? {
    val validLatitude = latitude?.takeIf { it in -90.0..90.0 }
    val validLongitude = longitude?.takeIf { it in -180.0..180.0 }
    return if (validLatitude != null && validLongitude != null) GeoPoint(validLatitude, validLongitude) else null
}

internal fun requireGeoPoint(latitude: Double?, longitude: Double?, field: String): GeoPoint =
    geoPointOrNull(latitude, longitude) ?: throw NetworkFailure.InvalidPayload(field)

internal fun String.requireNotBlank(field: String): String =
    takeUnless(String::isBlank) ?: throw NetworkFailure.InvalidPayload(field)

internal fun LocationType?.requireLocationKind(field: String): TransitLocationKind = when (this) {
    LocationType.STOP, null -> TransitLocationKind.STOP
    LocationType.STATION -> TransitLocationKind.STATION
    else -> throw NetworkFailure.InvalidPayload(field)
}
