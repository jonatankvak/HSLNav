package com.proj.hslnav.core.data.nearby

import com.proj.hslnav.core.model.NearbyTransitData

interface NearbyTransitRepository {
    /** The **Transit Locations** within [radiusMeters], after **Station Grouping**, nearest first. */
    suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean = false,
    ): Result<NearbyTransitData>
}
