package com.proj.hslnav.core.network.catalog

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.exception.ApolloException
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.di.DigitransitApiKey
import com.proj.hslnav.core.network.digitransit.generated.ModeStopCatalogQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.Mode
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import com.proj.hslnav.core.network.toNetworkFailure
import javax.inject.Inject

class ApolloModeStopCatalogRemoteSource @Inject constructor(
    private val apolloClient: ApolloClient,
    @DigitransitApiKey private val apiKey: String,
) : ModeStopCatalogRemoteSource {
    override suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog {
        if (apiKey.isBlank()) throw NetworkFailure.Configuration()

        val operation = ModeStopCatalogQuery(Optional.present(listOf(mode.toGraphQlMode())))
        val response = try {
            apolloClient.query(operation).execute()
        } catch (error: ApolloException) {
            throw error.toNetworkFailure()
        }

        response.exception?.let { throw it.toNetworkFailure() }
        if (response.hasErrors()) {
            throw NetworkFailure.GraphQl(response.errors.orEmpty().map { it.message })
        }

        val data = response.data ?: throw NetworkFailure.InvalidPayload("data")
        return data.toNetworkModeStopCatalog(mode)
    }
}

internal fun ModeStopCatalogQuery.Data.toNetworkModeStopCatalog(
    trackedMode: NetworkTrackedMode,
): NetworkModeStopCatalog {
    val routeList = routes ?: throw NetworkFailure.InvalidPayload("data.routes")
    val defaultMode = trackedMode.toNetworkTransitMode()
    val entries = mutableListOf<NetworkModeStopCatalogEntry>()
    var sawAnyStop = false

    routeList.forEach { route ->
        val routeMode = route?.mode?.toNetworkTransitModeOrNull() ?: defaultMode
        val modes = linkedSetOf(defaultMode, routeMode)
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

private fun ModeStopCatalogQuery.Stop.toCatalogEntry(
    modes: Set<NetworkTransitMode>,
): NetworkModeStopCatalogEntry? {
    val stopLocation = toNetworkLocation(modes)
    val parentLocation = parentStation?.toNetworkLocation(modes)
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

private fun ModeStopCatalogQuery.Stop.toNetworkLocation(
    modes: Set<NetworkTransitMode>,
): NetworkTransitLocation? {
    val id = gtfsId.takeUnless(String::isBlank)
    val stopName = name.takeUnless(String::isBlank)
    val latitude = lat
    val longitude = lon
    val kind = when (locationType) {
        LocationType.STATION -> NetworkTransitLocationKind.STATION
        LocationType.STOP, null -> NetworkTransitLocationKind.STOP
        else -> null
    }
    val hasIdentity = id != null && stopName != null
    val hasCoordsAndKind = latitude != null && longitude != null && kind != null
    return if (hasIdentity && hasCoordsAndKind) {
        NetworkTransitLocation(
            id = id,
            name = stopName,
            latitude = latitude,
            longitude = longitude,
            kind = kind,
            modes = modes,
        )
    } else {
        null
    }
}

private fun ModeStopCatalogQuery.ParentStation.toNetworkLocation(
    modes: Set<NetworkTransitMode>,
): NetworkTransitLocation? {
    val id = gtfsId.takeUnless(String::isBlank)
    val stationName = name.takeUnless(String::isBlank)
    val latitude = lat
    val longitude = lon
    val hasIdentity = id != null && stationName != null
    val hasCoords = latitude != null && longitude != null
    return if (hasIdentity && hasCoords) {
        NetworkTransitLocation(
            id = id,
            name = stationName,
            latitude = latitude,
            longitude = longitude,
            kind = NetworkTransitLocationKind.STATION,
            modes = modes,
        )
    } else {
        null
    }
}

private fun NetworkTrackedMode.toGraphQlMode(): Mode = when (this) {
    NetworkTrackedMode.METRO -> Mode.SUBWAY
    NetworkTrackedMode.FERRY -> Mode.FERRY
    NetworkTrackedMode.COMMUTER_RAIL -> Mode.RAIL
    NetworkTrackedMode.TRAM -> Mode.TRAM
}

private fun NetworkTrackedMode.toNetworkTransitMode(): NetworkTransitMode = when (this) {
    NetworkTrackedMode.METRO -> NetworkTransitMode.METRO
    NetworkTrackedMode.FERRY -> NetworkTransitMode.FERRY
    NetworkTrackedMode.COMMUTER_RAIL -> NetworkTransitMode.COMMUTER_RAIL
    NetworkTrackedMode.TRAM -> NetworkTransitMode.TRAM
}

private fun TransitMode.toNetworkTransitModeOrNull(): NetworkTransitMode? = when (this) {
    TransitMode.BUS -> NetworkTransitMode.BUS
    TransitMode.TRAM -> NetworkTransitMode.TRAM
    TransitMode.SUBWAY -> NetworkTransitMode.METRO
    TransitMode.RAIL -> NetworkTransitMode.COMMUTER_RAIL
    TransitMode.FERRY -> NetworkTransitMode.FERRY
    else -> null
}
