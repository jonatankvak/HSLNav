package com.proj.hslnav.core.network.nearby

import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NearbyTransitResponseMapperTest {
    @Test
    fun keepsDirectPlatformAndParentStationProvenance() {
        val response = NearbyTransitQuery.Data(
            stopsByRadius = NearbyTransitQuery.StopsByRadius(
                edges = listOf(
                    edge("HSL:platform-1", 180, TransitMode.RAIL),
                    edge("HSL:platform-2", 120, TransitMode.SUBWAY),
                ),
            ),
        )

        val items = response.toNetworkNearbyTransitData().items

        assertEquals(2, items.size)
        assertEquals("HSL:platform-2", items.first().location.id)
        assertEquals(NetworkTransitLocationKind.STOP, items.first().location.kind)
        assertEquals("HSL:station", items.first().parentStation?.id)
        assertEquals(NetworkTransitLocationKind.STATION, items.first().parentStation?.kind)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun rejectsAnItemWithoutWalkingDistance() {
        NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(
                listOf(
                    NearbyTransitQuery.Edge(
                        NearbyTransitQuery.Node(
                            distance = null,
                            stop = stop("HSL:platform", TransitMode.BUS),
                        ),
                    ),
                ),
            ),
        ).toNetworkNearbyTransitData()
    }

    @Test
    fun retainsValidItemsButRejectsMixedResponseFromCache() {
        val mapped = NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(
                listOf(
                    edge("HSL:valid", 90, TransitMode.BUS),
                    NearbyTransitQuery.Edge(node = null),
                ),
            ),
        ).toNetworkNearbyTransitData()

        assertEquals(listOf("HSL:valid"), mapped.items.map { it.location.id })
        assertFalse(mapped.cacheable)
    }
}

private fun edge(
    platformId: String,
    distance: Int,
    mode: TransitMode,
) = NearbyTransitQuery.Edge(
    node = NearbyTransitQuery.Node(
        distance = distance,
        stop = stop(platformId, mode),
    ),
)

private fun stop(platformId: String, mode: TransitMode) = NearbyTransitQuery.Stop(
    gtfsId = platformId,
    name = "Platform",
    lat = 60.17,
    lon = 24.94,
    locationType = LocationType.STOP,
    routes = listOf(NearbyTransitQuery.Route(mode)),
    parentStation = NearbyTransitQuery.ParentStation(
        gtfsId = "HSL:station",
        name = "Central",
        lat = 60.171,
        lon = 24.941,
        locationType = LocationType.STATION,
        routes = listOf(NearbyTransitQuery.Route1(mode)),
    ),
)
