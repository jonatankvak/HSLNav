package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.Territory
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BundledTerritoryAssetSource @Inject constructor() {
    private val cachedTerritories: List<Territory> by lazy {
        val stream = requireNotNull(
            BundledTerritoryAssetSource::class.java.classLoader
                ?.getResourceAsStream(RESOURCE_PATH),
        ) { "Bundled Helsinki territories resource not found at '$RESOURCE_PATH'." }
        val content = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        GeoJsonTerritoryParser.parseFeatureCollection(content)
    }

    fun getTerritories(): List<Territory> = cachedTerritories

    private companion object {
        const val RESOURCE_PATH = "territories/helsinki_territories.geojson"
    }
}
