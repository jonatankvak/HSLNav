package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory

interface TerritoryRepository {
    suspend fun getTerritories(): List<Territory>

    /** Finds the **Territory** around [position]. Null when [position] is outside the **HSL Service Area**. */
    suspend fun locateInServiceArea(position: GeoPoint): ServiceAreaPosition?
}
