package com.helstop.core.network.catalog

import com.helstop.core.model.TrackedMode
import com.helstop.core.model.TransitLocation

/** One **Stop** of a route, before **Station Grouping**. The same one can appear for several routes. */
data class NetworkModeStopCatalogEntry(
    val location: TransitLocation,
    val parentStation: TransitLocation? = null,
)

data class NetworkModeStopCatalog(
    val mode: TrackedMode,
    val entries: List<NetworkModeStopCatalogEntry>,
)
