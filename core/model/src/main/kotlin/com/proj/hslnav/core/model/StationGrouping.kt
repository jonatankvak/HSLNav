package com.proj.hslnav.core.model

/**
 * Applies **Station Grouping**: collapses child **Stops** sharing a parent **Station** into one
 * [TransitLocation] while merging their **Transport Modes**.
 */
fun <T> List<T>.groupByStation(
    locationOf: (T) -> TransitLocation,
    parentStationOf: (T) -> TransitLocation?,
): List<GroupedTransitLocation<T>> {
    if (isEmpty()) return emptyList()

    val grouped = linkedMapOf<String, MutableList<T>>()
    forEach { item ->
        val groupId = parentStationOf(item)?.id ?: locationOf(item).id
        grouped.getOrPut(groupId) { mutableListOf() }.add(item)
    }

    return grouped.entries.map { (groupId, group) ->
        val directLocation = group.firstOrNull { locationOf(it).id == groupId }?.let(locationOf)
        val parentLocation = group.firstNotNullOfOrNull(parentStationOf)
        val representative = directLocation ?: requireNotNull(parentLocation)

        val mergedModes = linkedSetOf<TransitMode>()
        parentLocation?.modes?.let(mergedModes::addAll)
        group.forEach { item ->
            parentStationOf(item)?.modes?.let(mergedModes::addAll)
            mergedModes.addAll(locationOf(item).modes)
        }

        val kind = if (
            parentLocation != null ||
            group.any { locationOf(it).kind == TransitLocationKind.STATION }
        ) {
            TransitLocationKind.STATION
        } else {
            representative.kind
        }

        GroupedTransitLocation(
            location = TransitLocation(
                id = representative.id,
                name = representative.name,
                position = representative.position,
                kind = kind,
                modes = mergedModes,
            ),
            sourceItems = group,
        )
    }
}

fun List<NearbyTransitItem>.groupNearbyByStation(): List<NearbyTransitItem> =
    groupByStation(
        locationOf = NearbyTransitItem::location,
        parentStationOf = NearbyTransitItem::parentStation,
    ).map { grouped ->
        NearbyTransitItem(
            location = grouped.location,
            walkingDistanceMeters = grouped.sourceItems.minOf(NearbyTransitItem::walkingDistanceMeters),
            parentStation = null,
        )
    }.sortedWith(
        compareBy(
            NearbyTransitItem::walkingDistanceMeters,
            { it.location.name },
            { it.location.id },
        ),
    )
