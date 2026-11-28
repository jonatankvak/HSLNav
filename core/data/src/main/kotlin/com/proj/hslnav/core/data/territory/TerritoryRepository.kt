package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import javax.inject.Inject
import javax.inject.Singleton

interface TerritoryRepository {
    fun getTerritories(): List<Territory>

    fun findTerritory(position: GeoPoint): Territory?
}

@Singleton
class BundledTerritoryRepository @Inject constructor() : TerritoryRepository {
    private val cachedTerritories: List<Territory> by lazy {
        val stream = requireNotNull(
            BundledTerritoryRepository::class.java.classLoader
                ?.getResourceAsStream(RESOURCE_PATH),
        ) { "Bundled Helsinki territories resource not found at '$RESOURCE_PATH'." }
        val content = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        GeoJsonTerritoryParser.parseFeatureCollection(content)
    }

    override fun getTerritories(): List<Territory> = cachedTerritories

    override fun findTerritory(position: GeoPoint): Territory? =
        TerritoryMatcher.findTerritory(position, cachedTerritories)

    private companion object {
        const val RESOURCE_PATH = "territories/helsinki_territories.geojson"
    }
}
