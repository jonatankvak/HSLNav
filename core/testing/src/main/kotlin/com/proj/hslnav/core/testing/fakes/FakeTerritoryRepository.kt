package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.territory.HslServiceArea
import com.proj.hslnav.core.data.territory.ServiceAreaPosition
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory

class FakeTerritoryRepository(
    territories: List<Territory> = emptyList(),
) : TerritoryRepository {
    @Volatile
    private var territories: List<Territory> = territories.toList()

    fun setTerritories(territories: List<Territory>) {
        this.territories = territories.toList()
    }

    override suspend fun getTerritories(): List<Territory> = territories

    override suspend fun locateInServiceArea(position: GeoPoint): ServiceAreaPosition? =
        HslServiceArea.locate(position, territories)
}
