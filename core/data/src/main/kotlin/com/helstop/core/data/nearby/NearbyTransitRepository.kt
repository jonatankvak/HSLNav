package com.helstop.core.data.nearby

import com.helstop.core.model.NearbyTransitData

interface NearbyTransitRepository {
    /** The **Transit Locations** within [radiusMeters], after **Station Grouping**, nearest first. */
    suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean = false,
    ): Result<NearbyTransitData>
}
