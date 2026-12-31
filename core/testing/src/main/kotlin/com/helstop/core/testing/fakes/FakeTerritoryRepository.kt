package com.helstop.core.testing.fakes

import com.helstop.core.data.territory.HslServiceArea
import com.helstop.core.data.territory.ServiceAreaPosition
import com.helstop.core.data.territory.TerritoryRepository
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.Territory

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
