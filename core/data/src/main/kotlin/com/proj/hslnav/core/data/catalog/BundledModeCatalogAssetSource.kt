package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.model.CatalogMode
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Singleton
class BundledModeCatalogAssetSource @Inject constructor() {
    private val cachedCatalogs: Map<CatalogMode, List<TransitLocation>> by lazy {
        val stream = requireNotNull(
            BundledModeCatalogAssetSource::class.java.classLoader
                ?.getResourceAsStream(RESOURCE_PATH),
        ) { "Bundled Mode Catalogs resource not found at '$RESOURCE_PATH'." }
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        parseCatalogs(text)
    }

    fun getCatalogLocations(mode: CatalogMode): List<TransitLocation> =
        cachedCatalogs[mode].orEmpty()

    private fun parseCatalogs(text: String): Map<CatalogMode, List<TransitLocation>> {
        val decoded = json.decodeFromString<Map<String, List<BundledCatalogLocationDto>>>(text)
        return CatalogMode.entries.associateWith { catalogMode ->
            decoded[catalogMode.name]
                .orEmpty()
                .map { dto -> dto.toDomain(catalogMode) }
                .sortedWith(compareBy(TransitLocation::name, TransitLocation::id))
        }
    }

    private companion object {
        const val RESOURCE_PATH = "catalogs/offline_mode_catalogs.json"
        val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class BundledCatalogLocationDto(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val kind: String,
) {
    fun toDomain(catalogMode: CatalogMode): TransitLocation = TransitLocation(
        id = id,
        name = name,
        position = GeoPoint(latitude = lat, longitude = lon),
        kind = when (kind) {
            "STATION" -> TransitLocationKind.STATION
            else -> TransitLocationKind.STOP
        },
        modes = setOf(catalogMode.transitMode),
    )
}
