package com.proj.hslnav.core.data.nearby

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val BUNDLED_NEARBY_RESOURCE_PATH = "nearby/helsinki_offline_stops.json"
private const val EARTH_RADIUS_METERS = 6_371_000.0

/**
 * Reads the bundled snapshot of real Helsinki stops and stations used as a Bundled Fallback
 * on keyless/demo builds or when offline with no cached bucket for the requested area.
 */
@Singleton
class BundledNearbyTransitAssetSource @Inject constructor() {
    private val cachedLocations: List<TransitLocation> by lazy {
        val stream = requireNotNull(
            BundledNearbyTransitAssetSource::class.java.classLoader
                ?.getResourceAsStream(BUNDLED_NEARBY_RESOURCE_PATH),
        ) {
            "Bundled Helsinki nearby stops resource not found at '$BUNDLED_NEARBY_RESOURCE_PATH'."
        }
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        parseLocations(text)
    }

    fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
    ): NearbyTransitData {
        val items = cachedLocations.mapNotNull { location ->
            val distanceMeters = haversineDistanceMeters(
                lat1 = latitude,
                lon1 = longitude,
                lat2 = location.position.latitude,
                lon2 = location.position.longitude,
            )
            if (distanceMeters <= radiusMeters) {
                NearbyTransitItem(
                    location = location,
                    walkingDistanceMeters = distanceMeters,
                )
            } else {
                null
            }
        }.sortedWith(
            compareBy(
                NearbyTransitItem::walkingDistanceMeters,
                { it.location.name },
                { it.location.id },
            ),
        )

        return NearbyTransitData(
            items = items,
            isOfflineFallback = true,
        )
    }

    private fun parseLocations(text: String): List<TransitLocation> =
        Json { ignoreUnknownKeys = true }
            .decodeFromString<List<BundledNearbyStopDto>>(text)
            .map(BundledNearbyStopDto::toDomain)
}

private fun haversineDistanceMeters(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double,
): Int {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val radLat1 = Math.toRadians(lat1)
    val radLat2 = Math.toRadians(lat2)

    val a = sin(dLat / 2).pow(2) +
        cos(radLat1) * cos(radLat2) * sin(dLon / 2).pow(2)
    val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    return (EARTH_RADIUS_METERS * c).roundToInt()
}

@Serializable
private data class BundledNearbyStopDto(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val kind: String,
    val modes: List<String>,
) {
    fun toDomain(): TransitLocation = TransitLocation(
        id = id,
        name = name,
        position = GeoPoint(latitude = lat, longitude = lon),
        kind = when (kind) {
            "STATION" -> TransitLocationKind.STATION
            else -> TransitLocationKind.STOP
        },
        modes = modes.mapNotNullTo(linkedSetOf()) { modeName ->
            TransitMode.entries.firstOrNull { it.name == modeName }
        }.ifEmpty { linkedSetOf(TransitMode.OTHER) },
    )
}
