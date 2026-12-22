package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.territory.TerritoryMatcher
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory

class FakeTerritoryRepository(
    private var territories: List<Territory> = emptyList(),
) : TerritoryRepository {
    fun setTerritories(territories: List<Territory>) {
        this.territories = territories
    }

    override fun getTerritories(): List<Territory> = territories

    override fun findTerritory(position: GeoPoint): Territory? =
        TerritoryMatcher.findTerritory(position, territories)
}
