package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal object GeoJsonTerritoryParser {
    fun parseFeatureCollection(geoJson: String): List<Territory> {
        val root = Json.parseToJsonElement(geoJson).jsonObject
        require(root["type"]?.jsonPrimitive?.content == "FeatureCollection") {
            "GeoJSON root must be a FeatureCollection."
        }
        val features = root["features"]?.jsonArray
            ?: error("GeoJSON FeatureCollection must contain a features array.")
        return features.map(::parseFeature)
    }

    private fun parseFeature(element: JsonElement): Territory {
        val feature = element.jsonObject
        val properties = feature["properties"]?.jsonObject
            ?: error("GeoJSON Feature must contain properties.")
        val geometry = feature["geometry"]?.jsonObject
            ?: error("GeoJSON Feature must contain geometry.")

        val id = properties["id"]?.jsonPrimitive?.content
            ?: error("Territory feature missing 'id'.")
        val name = properties["name"]?.jsonPrimitive?.content
            ?: error("Territory feature missing 'name'.")
        val description = properties["description"]?.jsonPrimitive?.content.orEmpty()
        val targetDiscoveryCount = properties["targetDiscoveryCount"]?.jsonPrimitive?.int
            ?: error("Territory '$id' missing 'targetDiscoveryCount'.")
        val claimDiscoveryCount = properties["claimDiscoveryCount"]?.jsonPrimitive?.int
            ?: error("Territory '$id' missing 'claimDiscoveryCount'.")

        val geometryType = geometry["type"]?.jsonPrimitive?.content
            ?: error("Territory '$id' geometry missing 'type'.")
        val coordinates = geometry["coordinates"]?.jsonArray
            ?: error("Territory '$id' geometry missing 'coordinates'.")

        val polygons = when (geometryType) {
            "Polygon" -> listOf(parsePolygon(coordinates))
            "MultiPolygon" -> coordinates.map { polygonElement ->
                parsePolygon(polygonElement.jsonArray)
            }
            else -> error("Unsupported GeoJSON geometry type '$geometryType' for territory '$id'.")
        }

        return Territory(
            id = id,
            name = name,
            description = description,
            targetDiscoveryCount = targetDiscoveryCount,
            claimDiscoveryCount = claimDiscoveryCount,
            polygons = polygons,
        )
    }

    private fun parsePolygon(rings: JsonArray): TerritoryPolygon {
        require(rings.isNotEmpty()) { "Polygon must contain an exterior ring." }
        val exterior = parseRing(rings.first().jsonArray)
        val holes = rings.drop(1).map { parseRing(it.jsonArray) }
        return TerritoryPolygon(exteriorRing = exterior, holes = holes)
    }

    private fun parseRing(points: JsonArray): List<GeoPoint> {
        val parsed = points.map { coordElement ->
            val coord = coordElement.jsonArray
            require(coord.size >= 2) { "GeoJSON coordinate must contain [longitude, latitude]." }
            val longitude = coord[0].jsonPrimitive.double
            val latitude = coord[1].jsonPrimitive.double
            GeoPoint(latitude = latitude, longitude = longitude)
        }
        return if (parsed.size > 3 && parsed.first() == parsed.last()) {
            parsed.dropLast(1)
        } else {
            parsed
        }
    }
}
