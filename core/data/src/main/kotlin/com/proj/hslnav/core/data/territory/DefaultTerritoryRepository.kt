package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultTerritoryRepository @Inject constructor(
    private val bundledAssetSource: BundledTerritoryAssetSource,
) : TerritoryRepository {
    override suspend fun getTerritories(): List<Territory> = bundledAssetSource.getTerritories()

    override suspend fun locateInServiceArea(position: GeoPoint): ServiceAreaPosition? =
        HslServiceArea.locate(position, bundledAssetSource.getTerritories())
}
