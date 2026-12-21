package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory

interface TerritoryRepository {
    fun getTerritories(): List<Territory>

    fun findTerritory(position: GeoPoint): Territory?
}
