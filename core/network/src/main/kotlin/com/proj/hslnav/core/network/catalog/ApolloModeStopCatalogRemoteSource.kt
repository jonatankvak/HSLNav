package com.proj.hslnav.core.network.catalog

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.di.DigitransitApiKey
import com.proj.hslnav.core.network.digitransit.generated.ModeStopCatalogQuery
import com.proj.hslnav.core.network.digitransit.generated.type.Mode
import com.proj.hslnav.core.network.queryData
import com.proj.hslnav.core.network.requireGeoPoint
import com.proj.hslnav.core.network.requireLocationKind
import com.proj.hslnav.core.network.requireNotBlank
import com.proj.hslnav.core.network.toTransitMode
import javax.inject.Inject

class ApolloModeStopCatalogRemoteSource @Inject constructor(
    private val apolloClient: ApolloClient,
    @DigitransitApiKey private val apiKey: String,
) : ModeStopCatalogRemoteSource {
    override suspend fun getModeStopCatalog(mode: TrackedMode): NetworkModeStopCatalog {
        if (apiKey.isBlank()) throw NetworkFailure.Configuration()

        val operation = ModeStopCatalogQuery(Optional.present(listOf(mode.toGraphQlMode())))
        return apolloClient.queryData(operation).toNetworkModeStopCatalog(mode)
    }
}

internal fun ModeStopCatalogQuery.Data.toNetworkModeStopCatalog(
    trackedMode: TrackedMode,
): NetworkModeStopCatalog {
    val routeList = routes ?: throw NetworkFailure.InvalidPayload("data.routes")
    val entries = mutableListOf<NetworkModeStopCatalogEntry>()
    var sawAnyStop = false

    routeList.forEach { route ->
        val routeMode = route?.mode.toTransitMode().takeUnless { it == TransitMode.OTHER }
        val modes = setOfNotNull(trackedMode.transitMode, routeMode)
        route?.stops.orEmpty().forEach { stop ->
            if (stop == null) return@forEach
            sawAnyStop = true
            stop.toCatalogEntry(modes)?.let(entries::add)
        }
    }

    if (sawAnyStop && entries.isEmpty()) {
        throw NetworkFailure.InvalidPayload("data.routes.stops")
    }

    return NetworkModeStopCatalog(
        mode = trackedMode,
        entries = entries,
    )
}

private fun ModeStopCatalogQuery.Stop.toCatalogEntry(modes: Set<TransitMode>): NetworkModeStopCatalogEntry? {
    val stopLocation = nullIfInvalid { toTransitLocation(modes) }
    val parentLocation = nullIfInvalid { parentStation?.toTransitLocation(modes) }
    return when {
        stopLocation != null -> NetworkModeStopCatalogEntry(
            location = stopLocation,
            parentStation = parentLocation,
        )
        parentLocation != null -> NetworkModeStopCatalogEntry(
            location = parentLocation,
            parentStation = null,
        )
        else -> null
    }
}

/** One unusable location is left out, because the rest of the catalog is still useful. */
private inline fun nullIfInvalid(map: () -> TransitLocation?): TransitLocation? = try {
    map()
} catch (_: NetworkFailure.InvalidPayload) {
    null
}

private fun ModeStopCatalogQuery.Stop.toTransitLocation(modes: Set<TransitMode>) = TransitLocation(
    id = gtfsId.requireNotBlank("routes.stops.gtfsId"),
    name = name.requireNotBlank("routes.stops.name"),
    position = requireGeoPoint(lat, lon, "routes.stops.lat/lon"),
    kind = locationType.requireLocationKind("routes.stops.locationType"),
    modes = modes,
)

private fun ModeStopCatalogQuery.ParentStation.toTransitLocation(modes: Set<TransitMode>) = TransitLocation(
    id = gtfsId.requireNotBlank("routes.stops.parentStation.gtfsId"),
    name = name.requireNotBlank("routes.stops.parentStation.name"),
    position = requireGeoPoint(lat, lon, "routes.stops.parentStation.lat/lon"),
    kind = TransitLocationKind.STATION,
    modes = modes,
)

private fun TrackedMode.toGraphQlMode(): Mode = when (this) {
    TrackedMode.METRO -> Mode.SUBWAY
    TrackedMode.FERRY -> Mode.FERRY
    TrackedMode.COMMUTER_RAIL -> Mode.RAIL
    TrackedMode.TRAM -> Mode.TRAM
}
