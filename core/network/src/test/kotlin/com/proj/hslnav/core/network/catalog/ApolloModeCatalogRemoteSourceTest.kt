@file:OptIn(com.apollographql.apollo.annotations.ApolloExperimental::class)

package com.proj.hslnav.core.network.catalog

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.testing.QueueTestNetworkTransport
import com.apollographql.apollo.testing.enqueueTestResponse
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.digitransit.generated.ModeCatalogQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.Mode
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ApolloModeCatalogRemoteSourceTest {
    @Test
    fun rollsUpChildStopsToParentStationAndDeduplicatesAcrossRoutes() = runTest {
        val client = ApolloClient.Builder()
            .networkTransport(QueueTestNetworkTransport())
            .build()
        val operation = ModeCatalogQuery(Optional.present(listOf(Mode.SUBWAY)))
        val kamppiParent = ModeCatalogQuery.ParentStation(
            __typename = "Stop",
            gtfsId = "HSL:1000002",
            name = "Kamppi",
            lat = 60.1689,
            lon = 24.9317,
            locationType = LocationType.STATION,
        )
        val data = ModeCatalogQuery.Data(
            routes = listOf(
                ModeCatalogQuery.Route(
                    __typename = "Route",
                    mode = TransitMode.SUBWAY,
                    stops = listOf(
                        ModeCatalogQuery.Stop(
                            __typename = "Stop",
                            gtfsId = "HSL:1020601",
                            name = "Kamppi platform 1",
                            lat = 60.1689,
                            lon = 24.9317,
                            locationType = LocationType.STOP,
                            parentStation = kamppiParent,
                        ),
                        ModeCatalogQuery.Stop(
                            __typename = "Stop",
                            gtfsId = "HSL:1020602",
                            name = "Kamppi platform 2",
                            lat = 60.1689,
                            lon = 24.9317,
                            locationType = LocationType.STOP,
                            parentStation = kamppiParent,
                        ),
                    ),
                ),
                ModeCatalogQuery.Route(
                    __typename = "Route",
                    mode = TransitMode.SUBWAY,
                    stops = listOf(
                        ModeCatalogQuery.Stop(
                            __typename = "Stop",
                            gtfsId = "HSL:1020603",
                            name = "Kamppi platform 1",
                            lat = 60.1689,
                            lon = 24.9317,
                            locationType = LocationType.STOP,
                            parentStation = kamppiParent,
                        ),
                        ModeCatalogQuery.Stop(
                            __typename = "Stop",
                            gtfsId = "HSL:1000001",
                            name = "Rautatientori",
                            lat = 60.1712,
                            lon = 24.9414,
                            locationType = LocationType.STATION,
                            parentStation = null,
                        ),
                    ),
                ),
            ),
        )
        client.enqueueTestResponse(operation, data)

        val catalog = ApolloModeCatalogRemoteSource(client, "test-key")
            .getModeCatalog(NetworkCatalogMode.METRO)

        assertEquals(NetworkCatalogMode.METRO, catalog.mode)
        assertEquals(listOf("HSL:1000002", "HSL:1000001"), catalog.locations.map { it.id })
        assertEquals(listOf("Kamppi", "Rautatientori"), catalog.locations.map { it.name })
        assertEquals(
            setOf(NetworkTransitLocationKind.STATION),
            catalog.locations.map { it.kind }.toSet(),
        )
        assertEquals(setOf(NetworkTransitMode.SUBWAY), catalog.locations.first().modes)
    }

    @Test(expected = NetworkFailure.Configuration::class)
    fun missingApiKeyFailsBeforeNetworkExecution() = runTest {
        val client = ApolloClient.Builder()
            .networkTransport(QueueTestNetworkTransport())
            .build()

        ApolloModeCatalogRemoteSource(client, "").getModeCatalog(NetworkCatalogMode.FERRY)
    }
}
