package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.data.json.JsonValue
import com.proj.hslnav.core.data.json.asArray
import com.proj.hslnav.core.data.json.asDouble
import com.proj.hslnav.core.data.json.asInt
import com.proj.hslnav.core.data.json.asObject
import com.proj.hslnav.core.data.json.asString
import com.proj.hslnav.core.data.json.parseJson
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon

internal object GeoJsonTerritoryParser {
    fun parseFeatureCollection(geoJson: String): List<Territory> {
        val root = parseJson(geoJson).asObject().entries
        require(root["type"]?.asString() == "FeatureCollection") {
            "GeoJSON root must be a FeatureCollection."
        }
        val features = root["features"]?.asArray()?.items
            ?: error("GeoJSON FeatureCollection must contain a features array.")
        return features.map(::parseFeature)
    }

    private fun parseFeature(value: JsonValue): Territory {
        val feature = value.asObject().entries
        val properties = feature["properties"]?.asObject()?.entries
            ?: error("GeoJSON Feature must contain properties.")
        val geometry = feature["geometry"]?.asObject()?.entries
            ?: error("GeoJSON Feature must contain geometry.")

        val id = properties["id"]?.asString() ?: error("Territory feature missing 'id'.")
        val name = properties["name"]?.asString() ?: error("Territory feature missing 'name'.")
        val description = properties["description"]?.asString().orEmpty()
        val targetDiscoveryCount = properties["targetDiscoveryCount"]?.asInt()
            ?: error("Territory '$id' missing 'targetDiscoveryCount'.")
        val claimDiscoveryCount = properties["claimDiscoveryCount"]?.asInt()
            ?: error("Territory '$id' missing 'claimDiscoveryCount'.")

        val geometryType = geometry["type"]?.asString()
            ?: error("Territory '$id' geometry missing 'type'.")
        val coordinates = geometry["coordinates"]?.asArray()?.items
            ?: error("Territory '$id' geometry missing 'coordinates'.")

        val polygons = when (geometryType) {
            "Polygon" -> listOf(parsePolygon(coordinates))
            "MultiPolygon" -> coordinates.map { polygonValue ->
                parsePolygon(polygonValue.asArray().items)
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

    private fun parsePolygon(rings: List<JsonValue>): TerritoryPolygon {
        require(rings.isNotEmpty()) { "Polygon must contain an exterior ring." }
        val exterior = parseRing(rings.first().asArray().items)
        val holes = rings.drop(1).map { parseRing(it.asArray().items) }
        return TerritoryPolygon(exteriorRing = exterior, holes = holes)
    }

    private fun parseRing(points: List<JsonValue>): List<GeoPoint> {
        val parsed = points.map { coordValue ->
            val coord = coordValue.asArray().items
            require(coord.size >= 2) { "GeoJSON coordinate must contain [longitude, latitude]." }
            val longitude = coord[0].asDouble()
            val latitude = coord[1].asDouble()
            GeoPoint(latitude = latitude, longitude = longitude)
        }
        return if (parsed.size > 3 && parsed.first() == parsed.last()) {
            parsed.dropLast(1)
        } else {
            parsed
        }
    }
}
