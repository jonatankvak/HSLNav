package com.proj.hslnav.core.network.nearby

import com.proj.hslnav.core.model.NearbyTransitItem

/** @property cacheable false when unusable items were left out, so the response is incomplete. */
data class NetworkNearbyTransitData(
    val items: List<NearbyTransitItem>,
    val cacheable: Boolean = true,
)
