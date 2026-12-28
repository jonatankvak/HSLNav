package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory

interface TerritoryRepository {
    suspend fun getTerritories(): List<Territory>

    suspend fun findTerritory(position: GeoPoint): Territory?
}
