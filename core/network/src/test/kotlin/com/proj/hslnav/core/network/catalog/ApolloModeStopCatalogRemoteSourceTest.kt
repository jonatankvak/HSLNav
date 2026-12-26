@file:OptIn(com.apollographql.apollo.annotations.ApolloExperimental::class)

package com.proj.hslnav.core.network.catalog

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.testing.QueueTestNetworkTransport
import com.apollographql.apollo.testing.enqueueTestResponse
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.digitransit.generated.ModeStopCatalogQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.Mode
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApolloModeStopCatalogRemoteSourceTest {
    @Test
    fun mapsRouteStopsWithParentStationProvenanceAndUnifiedModes() = runTest {
        val client = ApolloClient.Builder()
            .networkTransport(QueueTestNetworkTransport())
            .build()
        val operation = ModeStopCatalogQuery(Optional.present(listOf(Mode.SUBWAY)))
        val kamppiParent = ModeStopCatalogQuery.ParentStation(
            gtfsId = "HSL:1000002",
            name = "Kamppi",
            lat = 60.1689,
            lon = 24.9317,
            locationType = LocationType.STATION,
        )
        val data = ModeStopCatalogQuery.Data(
            routes = listOf(
                ModeStopCatalogQuery.Route(
                    mode = TransitMode.SUBWAY,
                    stops = listOf(
                        ModeStopCatalogQuery.Stop(
                            gtfsId = "HSL:1020601",
                            name = "Kamppi platform 1",
                            lat = 60.1689,
                            lon = 24.9317,
                            locationType = LocationType.STOP,
                            parentStation = kamppiParent,
                        ),
                        ModeStopCatalogQuery.Stop(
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

        val catalog = ApolloModeStopCatalogRemoteSource(client, "test-key")
            .getModeStopCatalog(NetworkTrackedMode.METRO)

        assertEquals(NetworkTrackedMode.METRO, catalog.mode)
        assertEquals(2, catalog.entries.size)
        assertEquals("HSL:1020601", catalog.entries[0].location.id)
        assertEquals(NetworkTransitLocationKind.STOP, catalog.entries[0].location.kind)
        assertEquals("HSL:1000002", catalog.entries[0].parentStation?.id)
        assertEquals(setOf(NetworkTransitMode.METRO), catalog.entries[0].location.modes)
        assertEquals("HSL:1000001", catalog.entries[1].location.id)
        assertEquals(NetworkTransitLocationKind.STATION, catalog.entries[1].location.kind)
        assertNull(catalog.entries[1].parentStation)
    }

    @Test(expected = NetworkFailure.Configuration::class)
    fun missingApiKeyFailsBeforeNetworkExecution() = runTest {
        val client = ApolloClient.Builder()
            .networkTransport(QueueTestNetworkTransport())
            .build()

        ApolloModeStopCatalogRemoteSource(client, "").getModeStopCatalog(NetworkTrackedMode.FERRY)
    }

    @Test
    fun mapsTramCommuterRailAndFerryModesWithExpectedGraphQlQueries() = runTest {
        val cases = listOf(
            Triple(NetworkTrackedMode.TRAM, Mode.TRAM, TransitMode.TRAM to NetworkTransitMode.TRAM),
            Triple(
                NetworkTrackedMode.COMMUTER_RAIL,
                Mode.RAIL,
                TransitMode.RAIL to NetworkTransitMode.COMMUTER_RAIL,
            ),
            Triple(NetworkTrackedMode.FERRY, Mode.FERRY, TransitMode.FERRY to NetworkTransitMode.FERRY),
        )

        cases.forEach { (trackedMode, graphQlMode, modePair) ->
            val (routeMode, expectedNetworkMode) = modePair
            val client = ApolloClient.Builder()
                .networkTransport(QueueTestNetworkTransport())
                .build()
            val operation = ModeStopCatalogQuery(Optional.present(listOf(graphQlMode)))
            val data = ModeStopCatalogQuery.Data(
                routes = listOf(
                    ModeStopCatalogQuery.Route(
                        mode = routeMode,
                        stops = listOf(
                            ModeStopCatalogQuery.Stop(
                                gtfsId = "HSL:${trackedMode.name}",
                                name = "Stop ${trackedMode.name}",
                                lat = 60.17,
                                lon = 24.94,
                                locationType = null,
                                parentStation = null,
                            ),
                        ),
                    ),
                ),
            )
            client.enqueueTestResponse(operation, data)

            val catalog = ApolloModeStopCatalogRemoteSource(client, "test-key")
                .getModeStopCatalog(trackedMode)

            assertEquals(trackedMode, catalog.mode)
            val entry = catalog.entries.single()
            assertEquals("HSL:${trackedMode.name}", entry.location.id)
            assertEquals(NetworkTransitLocationKind.STOP, entry.location.kind)
            assertEquals(setOf(expectedNetworkMode), entry.location.modes)
        }
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun nullRoutesThrowsInvalidPayload() {
        ModeStopCatalogQuery.Data(routes = null)
            .toNetworkModeStopCatalog(NetworkTrackedMode.METRO)
    }

    @Test
    fun skipsStopsWithMalformedCoordinatesWhileRetainingValidStops() {
        val data = ModeStopCatalogQuery.Data(
            routes = listOf(
                ModeStopCatalogQuery.Route(
                    mode = TransitMode.TRAM,
                    stops = listOf(
                        ModeStopCatalogQuery.Stop(
                            gtfsId = "HSL:bad-lat",
                            name = "Bad Lat",
                            lat = 91.0,
                            lon = 24.94,
                            locationType = LocationType.STOP,
                            parentStation = null,
                        ),
                        ModeStopCatalogQuery.Stop(
                            gtfsId = "HSL:nan-lon",
                            name = "NaN Lon",
                            lat = 60.17,
                            lon = Double.NaN,
                            locationType = LocationType.STOP,
                            parentStation = null,
                        ),
                        ModeStopCatalogQuery.Stop(
                            gtfsId = "HSL:inf-lat",
                            name = "Inf Lat",
                            lat = Double.POSITIVE_INFINITY,
                            lon = 24.94,
                            locationType = LocationType.STOP,
                            parentStation = null,
                        ),
                        ModeStopCatalogQuery.Stop(
                            gtfsId = "HSL:valid",
                            name = "Valid Stop",
                            lat = 60.17,
                            lon = 24.94,
                            locationType = LocationType.STOP,
                            parentStation = ModeStopCatalogQuery.ParentStation(
                                gtfsId = "HSL:bad-parent",
                                name = "Bad Parent",
                                lat = -95.0,
                                lon = 24.94,
                                locationType = LocationType.STATION,
                            ),
                        ),
                    ),
                ),
            ),
        )

        val catalog = data.toNetworkModeStopCatalog(NetworkTrackedMode.TRAM)

        val entry = catalog.entries.single()
        assertEquals("HSL:valid", entry.location.id)
        assertNull(entry.parentStation)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun throwsInvalidPayloadWhenEveryStopHasMalformedCoordinates() {
        val data = ModeStopCatalogQuery.Data(
            routes = listOf(
                ModeStopCatalogQuery.Route(
                    mode = TransitMode.TRAM,
                    stops = listOf(
                        ModeStopCatalogQuery.Stop(
                            gtfsId = "HSL:bad-lon",
                            name = "Bad Lon",
                            lat = 60.17,
                            lon = 181.0,
                            locationType = LocationType.STOP,
                            parentStation = null,
                        ),
                    ),
                ),
            ),
        )

        data.toNetworkModeStopCatalog(NetworkTrackedMode.TRAM)
    }
}
