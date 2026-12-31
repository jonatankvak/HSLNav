package com.helstop.core.data.nearby

import com.helstop.core.model.NearbyTransitItem
import com.helstop.core.model.groupByStation
import com.helstop.core.network.nearby.NetworkNearbyTransitEntry

internal val NearestFirst: Comparator<NearbyTransitItem> = compareBy(
    NearbyTransitItem::walkingDistanceMeters,
    { it.location.name },
    { it.location.id },
)

/** Applies **Station Grouping**. A **Station** is as far away as its nearest **Stop**. */
internal fun List<NetworkNearbyTransitEntry>.toNearbyTransitItems(): List<NearbyTransitItem> =
    groupByStation(
        locationOf = NetworkNearbyTransitEntry::location,
        parentStationOf = NetworkNearbyTransitEntry::parentStation,
    ).map { grouped ->
        NearbyTransitItem(
            location = grouped.location,
            walkingDistanceMeters = grouped.sourceItems.minOf(NetworkNearbyTransitEntry::walkingDistanceMeters),
        )
    }.sortedWith(NearestFirst)
