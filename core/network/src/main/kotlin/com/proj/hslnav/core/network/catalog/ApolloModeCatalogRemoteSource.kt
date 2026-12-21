package com.proj.hslnav.core.network.catalog

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.exception.ApolloException
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.di.DigitransitApiKey
import com.proj.hslnav.core.network.digitransit.generated.ModeCatalogQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.Mode
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import com.proj.hslnav.core.network.toNetworkFailure
import javax.inject.Inject

class ApolloModeCatalogRemoteSource @Inject constructor(
    private val apolloClient: ApolloClient,
    @DigitransitApiKey private val apiKey: String,
) : ModeCatalogRemoteSource {
    override suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog {
        if (apiKey.isBlank()) throw NetworkFailure.Configuration()

        val operation = ModeCatalogQuery(Optional.present(listOf(mode.toGraphQlMode())))
        val response = try {
            apolloClient
                .query(operation)
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .doNotStore(true)
                .execute()
        } catch (error: ApolloException) {
            throw error.toNetworkFailure()
        }

        response.exception?.let { throw it.toNetworkFailure() }
        if (response.hasErrors()) {
            throw NetworkFailure.GraphQl(response.errors.orEmpty().map { it.message })
        }

        val data = response.data ?: throw NetworkFailure.InvalidPayload("data")
        return data.toNetworkModeCatalog(mode)
    }
}

internal fun ModeCatalogQuery.Data.toNetworkModeCatalog(
    catalogMode: NetworkCatalogMode,
): NetworkModeCatalog {
    val routeList = routes ?: throw NetworkFailure.InvalidPayload("data.routes")
    val defaultMode = catalogMode.toNetworkTransitMode()
    val canonicalLocations = linkedMapOf<String, NetworkTransitLocation>()
    var sawAnyStop = false

    routeList.forEach { route ->
        val routeMode = route?.mode?.toNetworkTransitModeOrNull() ?: defaultMode
        route?.stops.orEmpty().forEach { stop ->
            if (stop == null) return@forEach
            sawAnyStop = true
            val canonical = stop.toCanonicalNetworkLocation(
                modes = linkedSetOf(defaultMode, routeMode),
            ) ?: return@forEach

            val existing = canonicalLocations[canonical.id]
            canonicalLocations[canonical.id] = if (existing == null) {
                canonical
            } else {
                existing.copy(modes = existing.modes + canonical.modes)
            }
        }
    }

    if (sawAnyStop && canonicalLocations.isEmpty()) {
        throw NetworkFailure.InvalidPayload("data.routes.stops")
    }

    return NetworkModeCatalog(
        mode = catalogMode,
        locations = canonicalLocations.values.sortedWith(
            compareBy(NetworkTransitLocation::name, NetworkTransitLocation::id),
        ),
    )
}

private fun ModeCatalogQuery.Stop.toCanonicalNetworkLocation(
    modes: Set<NetworkTransitMode>,
): NetworkTransitLocation? {
    val parent = parentStation
    if (parent != null) {
        val id = parent.gtfsId.takeUnless(String::isBlank) ?: return null
        val name = parent.name.takeUnless(String::isBlank) ?: return null
        val lat = parent.lat ?: return null
        val lon = parent.lon ?: return null
        return NetworkTransitLocation(
            id = id,
            name = name,
            latitude = lat,
            longitude = lon,
            kind = NetworkTransitLocationKind.STATION,
            modes = modes,
        )
    }

    val id = gtfsId.takeUnless(String::isBlank) ?: return null
    val name = name.takeUnless(String::isBlank) ?: return null
    val lat = lat ?: return null
    val lon = lon ?: return null
    val kind = when (locationType) {
        LocationType.STATION -> NetworkTransitLocationKind.STATION
        LocationType.STOP, null -> NetworkTransitLocationKind.STOP
        else -> return null
    }
    return NetworkTransitLocation(
        id = id,
        name = name,
        latitude = lat,
        longitude = lon,
        kind = kind,
        modes = modes,
    )
}

private fun NetworkCatalogMode.toGraphQlMode(): Mode = when (this) {
    NetworkCatalogMode.METRO -> Mode.SUBWAY
    NetworkCatalogMode.FERRY -> Mode.FERRY
    NetworkCatalogMode.COMMUTER_RAIL -> Mode.RAIL
    NetworkCatalogMode.TRAM -> Mode.TRAM
}

private fun NetworkCatalogMode.toNetworkTransitMode(): NetworkTransitMode = when (this) {
    NetworkCatalogMode.METRO -> NetworkTransitMode.SUBWAY
    NetworkCatalogMode.FERRY -> NetworkTransitMode.FERRY
    NetworkCatalogMode.COMMUTER_RAIL -> NetworkTransitMode.RAIL
    NetworkCatalogMode.TRAM -> NetworkTransitMode.TRAM
}

private fun TransitMode.toNetworkTransitModeOrNull(): NetworkTransitMode? = when (this) {
    TransitMode.BUS -> NetworkTransitMode.BUS
    TransitMode.TRAM -> NetworkTransitMode.TRAM
    TransitMode.SUBWAY -> NetworkTransitMode.SUBWAY
    TransitMode.RAIL -> NetworkTransitMode.RAIL
    TransitMode.FERRY -> NetworkTransitMode.FERRY
    else -> null
}
