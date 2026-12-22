package com.proj.hslnav.core.data.nearby

import com.proj.hslnav.core.data.toTransitLocationKind
import com.proj.hslnav.core.data.toTransitModeOrNull
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.distanceMetersTo
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val BUNDLED_NEARBY_RESOURCE_PATH = "nearby/helsinki_offline_stops.json"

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
        val center = GeoPoint(latitude, longitude)
        val items = cachedLocations.mapNotNull { location ->
            val distanceMeters = center.distanceMetersTo(location.position)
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
        kind = kind.toTransitLocationKind(),
        modes = modes.mapNotNullTo(linkedSetOf(), String::toTransitModeOrNull)
            .ifEmpty { linkedSetOf(TransitMode.OTHER) },
    )
}
