package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.data.json.asArray
import com.proj.hslnav.core.data.json.asDouble
import com.proj.hslnav.core.data.json.asObject
import com.proj.hslnav.core.data.json.asString
import com.proj.hslnav.core.data.json.parseJson
import com.proj.hslnav.core.model.CatalogMode
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OfflineModeCatalogLoader @Inject constructor() {
    private val cachedCatalogs: Map<CatalogMode, List<TransitLocation>> by lazy {
        val stream = requireNotNull(
            OfflineModeCatalogLoader::class.java.classLoader
                ?.getResourceAsStream(RESOURCE_PATH),
        ) { "Bundled offline Mode Catalogs resource not found at '$RESOURCE_PATH'." }
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        parseCatalogs(text)
    }

    fun getCatalogLocations(mode: CatalogMode): List<TransitLocation> =
        cachedCatalogs[mode].orEmpty()

    private fun parseCatalogs(json: String): Map<CatalogMode, List<TransitLocation>> {
        val root = parseJson(json).asObject().entries
        return CatalogMode.entries.associateWith { catalogMode ->
            val items = root[catalogMode.name]?.asArray()?.items.orEmpty()
            items.map { item ->
                val obj = item.asObject().entries
                TransitLocation(
                    id = obj["id"]?.asString() ?: error("Catalog entry missing 'id'."),
                    name = obj["name"]?.asString() ?: error("Catalog entry missing 'name'."),
                    position = GeoPoint(
                        latitude = obj["lat"]?.asDouble() ?: error("Catalog entry missing 'lat'."),
                        longitude = obj["lon"]?.asDouble() ?: error("Catalog entry missing 'lon'."),
                    ),
                    kind = when (obj["kind"]?.asString()) {
                        "STATION" -> TransitLocationKind.STATION
                        else -> TransitLocationKind.STOP
                    },
                    modes = setOf(catalogMode.transitMode),
                )
            }.sortedWith(compareBy(TransitLocation::name, TransitLocation::id))
        }
    }

    private companion object {
        const val RESOURCE_PATH = "catalogs/offline_mode_catalogs.json"
    }
}
