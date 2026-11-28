package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal object GeoJsonTerritoryParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseFeatureCollection(geoJson: String): List<Territory> {
        val collection = json.decodeFromString<GeoJsonFeatureCollectionDto>(geoJson)
        require(collection.type == "FeatureCollection") {
            "GeoJSON root must be a FeatureCollection."
        }
        return collection.features.map(::toDomain)
    }

    private fun toDomain(feature: GeoJsonFeatureDto): Territory {
        val polygons = when (val geo = feature.geometry) {
            is GeoJsonGeometryDto.Polygon -> listOf(parsePolygon(geo.coordinates))
            is GeoJsonGeometryDto.MultiPolygon -> geo.coordinates.map(::parsePolygon)
        }
        return Territory(
            id = feature.properties.id,
            name = feature.properties.name,
            description = feature.properties.description,
            targetDiscoveryCount = feature.properties.targetDiscoveryCount,
            claimDiscoveryCount = feature.properties.claimDiscoveryCount,
            polygons = polygons,
        )
    }

    private fun parsePolygon(rings: List<List<List<Double>>>): TerritoryPolygon {
        require(rings.isNotEmpty()) { "Polygon must contain an exterior ring." }
        val exterior = parseRing(rings.first())
        val holes = rings.drop(1).map(::parseRing)
        return TerritoryPolygon(exteriorRing = exterior, holes = holes)
    }

    private fun parseRing(points: List<List<Double>>): List<GeoPoint> {
        val parsed = points.map { coord ->
            require(coord.size >= 2) { "GeoJSON coordinate must contain [longitude, latitude]." }
            GeoPoint(latitude = coord[1], longitude = coord[0])
        }
        return if (parsed.size > 3 && parsed.first() == parsed.last()) {
            parsed.dropLast(1)
        } else {
            parsed
        }
    }
}

@Serializable
private data class GeoJsonFeatureCollectionDto(
    val type: String,
    val features: List<GeoJsonFeatureDto>,
)

@Serializable
private data class GeoJsonFeatureDto(
    val properties: TerritoryPropertiesDto,
    val geometry: GeoJsonGeometryDto,
)

@Serializable
private data class TerritoryPropertiesDto(
    val id: String,
    val name: String,
    val description: String = "",
    val targetDiscoveryCount: Int,
    val claimDiscoveryCount: Int,
)

@Serializable
private sealed interface GeoJsonGeometryDto {
    @Serializable
    @SerialName("Polygon")
    data class Polygon(
        val coordinates: List<List<List<Double>>>,
    ) : GeoJsonGeometryDto

    @Serializable
    @SerialName("MultiPolygon")
    data class MultiPolygon(
        val coordinates: List<List<List<List<Double>>>>,
    ) : GeoJsonGeometryDto
}
