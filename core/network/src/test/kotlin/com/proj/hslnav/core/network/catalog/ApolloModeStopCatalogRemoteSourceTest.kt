@file:OptIn(com.apollographql.apollo.annotations.ApolloExperimental::class)

package com.proj.hslnav.core.network.catalog

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.apollo.testing.QueueTestNetworkTransport
import com.apollographql.apollo.testing.enqueueTestResponse
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.digitransit.generated.ModeStopCatalogQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.Mode
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode as GraphQlTransitMode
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
                    mode = GraphQlTransitMode.SUBWAY,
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
            .getModeStopCatalog(TrackedMode.METRO)

        assertEquals(TrackedMode.METRO, catalog.mode)
        assertEquals(2, catalog.entries.size)
        assertEquals("HSL:1020601", catalog.entries[0].location.id)
        assertEquals(TransitLocationKind.STOP, catalog.entries[0].location.kind)
        assertEquals("HSL:1000002", catalog.entries[0].parentStation?.id)
        assertEquals(setOf(TransitMode.METRO), catalog.entries[0].location.modes)
        assertEquals("HSL:1000001", catalog.entries[1].location.id)
        assertEquals(TransitLocationKind.STATION, catalog.entries[1].location.kind)
        assertNull(catalog.entries[1].parentStation)
    }

    @Test(expected = NetworkFailure.Configuration::class)
    fun missingApiKeyFailsBeforeNetworkExecution() = runTest {
        val client = ApolloClient.Builder()
            .networkTransport(QueueTestNetworkTransport())
            .build()

        ApolloModeStopCatalogRemoteSource(client, "").getModeStopCatalog(TrackedMode.FERRY)
    }

    @Test
    fun mapsTramCommuterRailAndFerryModesWithExpectedGraphQlQueries() = runTest {
        val cases = listOf(
            Triple(TrackedMode.TRAM, Mode.TRAM, GraphQlTransitMode.TRAM to TransitMode.TRAM),
            Triple(
                TrackedMode.COMMUTER_RAIL,
                Mode.RAIL,
                GraphQlTransitMode.RAIL to TransitMode.COMMUTER_RAIL,
            ),
            Triple(TrackedMode.FERRY, Mode.FERRY, GraphQlTransitMode.FERRY to TransitMode.FERRY),
        )

        cases.forEach { (trackedMode, graphQlMode, modePair) ->
            val (routeMode, expectedMode) = modePair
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
            assertEquals(TransitLocationKind.STOP, entry.location.kind)
            assertEquals(setOf(expectedMode), entry.location.modes)
        }
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun nullRoutesThrowsInvalidPayload() {
        ModeStopCatalogQuery.Data(routes = null)
            .toNetworkModeStopCatalog(TrackedMode.METRO)
    }

    @Test
    fun skipsStopsWithMalformedCoordinatesWhileRetainingValidStops() {
        val data = ModeStopCatalogQuery.Data(
            routes = listOf(
                ModeStopCatalogQuery.Route(
                    mode = GraphQlTransitMode.TRAM,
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

        val catalog = data.toNetworkModeStopCatalog(TrackedMode.TRAM)

        val entry = catalog.entries.single()
        assertEquals("HSL:valid", entry.location.id)
        assertNull(entry.parentStation)
    }

    @Test
    fun skipsBlankNamesAndUnsupportedLocationTypesAndIgnoresUnknownRouteModes() {
        val valid = ModeStopCatalogQuery.Stop(
            gtfsId = "HSL:valid",
            name = "Valid Stop",
            lat = 60.17,
            lon = 24.94,
            locationType = LocationType.STOP,
            parentStation = null,
        )
        val data = ModeStopCatalogQuery.Data(
            routes = listOf(
                ModeStopCatalogQuery.Route(
                    mode = GraphQlTransitMode.FUNICULAR,
                    stops = listOf(
                        valid.copy(gtfsId = "HSL:blank-name", name = " "),
                        valid.copy(gtfsId = "HSL:entrance", locationType = LocationType.ENTRANCE),
                        valid,
                    ),
                ),
            ),
        )

        val entry = data.toNetworkModeStopCatalog(TrackedMode.TRAM).entries.single()

        assertEquals("HSL:valid", entry.location.id)
        assertEquals(setOf(TransitMode.TRAM), entry.location.modes)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun throwsInvalidPayloadWhenEveryStopHasMalformedCoordinates() {
        val data = ModeStopCatalogQuery.Data(
            routes = listOf(
                ModeStopCatalogQuery.Route(
                    mode = GraphQlTransitMode.TRAM,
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

        data.toNetworkModeStopCatalog(TrackedMode.TRAM)
    }
}
