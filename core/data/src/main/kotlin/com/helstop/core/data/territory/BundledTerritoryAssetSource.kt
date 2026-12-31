package com.helstop.core.data.territory

import com.helstop.core.common.coroutines.IoDispatcher
import com.helstop.core.data.BundledFile
import com.helstop.core.model.Territory
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher

@Singleton
class BundledTerritoryAssetSource @Inject constructor(
    @IoDispatcher dispatcher: CoroutineDispatcher,
) {
    private val territories = BundledFile(RESOURCE_PATH, dispatcher, GeoJsonTerritoryParser::parseFeatureCollection)

    suspend fun getTerritories(): List<Territory> = territories.get()

    private companion object {
        const val RESOURCE_PATH = "territories/helsinki_territories.geojson"
    }
}
