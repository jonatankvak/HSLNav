package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.territory.ServiceAreaPosition
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
import com.proj.hslnav.core.testing.fixtures.kamppiStation
import com.proj.hslnav.core.testing.fixtures.lasipalatsiStop
import com.proj.hslnav.core.testing.fixtures.sampleHelsinkiTerritories
import com.proj.hslnav.core.testing.fixtures.sampleNearbyTransitItem
import com.proj.hslnav.core.testing.fixtures.sampleTransitLocation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreAreaFeedTest {
    private val territories = CountingTerritoryRepository()
    private val nearby = centralHelsinkiStopsRepository()

    @Test
    fun fixInsideTheServiceArea_isResolvedOnce() = runTest {
        val fix = fixAt(HelsinkiTestCoordinates.Kallio)

        val location = createFeed().moveTo(fix)

        assertEquals(fix, location.state)
        assertEquals(HelsinkiTestCoordinates.Kallio, location.userPosition)
        assertEquals("kallio", location.territory?.id)
        assertEquals(listOf(HelsinkiTestCoordinates.Kallio), territories.located)
    }

    @Test
    fun withoutAUsableFix_previewsCentralHelsinki() = runTest {
        val feed = createFeed()

        listOf(
            LocationState.PermissionRequired,
            LocationState.ProviderDisabled,
            LocationState.Locating,
            fixAt(HelsinkiTestCoordinates.OutsideHslServiceArea),
        ).forEach { state ->
            val location = feed.moveTo(state)

            assertEquals(state, location.state)
            assertNull(location.userPosition)
            assertEquals("central", location.territory?.id)
        }
    }

    @Test
    fun stopsReload_onlyAfterMovingAHundredMeters() = runTest {
        val feed = createFeed()
        feed.load(forceRefresh = false)
        advanceUntilIdle()

        feed.moveTo(fixAt(HelsinkiCenter.north(meters = 95)))
        advanceUntilIdle()
        assertEquals(1, nearby.forceRefreshCalls.size)

        feed.moveTo(fixAt(HelsinkiCenter.north(meters = 105)))
        advanceUntilIdle()
        assertEquals(2, nearby.forceRefreshCalls.size)
    }

    @Test
    fun loadedStops_stayVisibleUntilThePlayerIsEightHundredMetersAway() = runTest {
        val feed = createFeed()
        feed.load(forceRefresh = false)
        advanceUntilIdle()

        feed.moveTo(fixAt(HelsinkiCenter.north(meters = 790)))
        assertEquals(NearbyTransitUiState.Content(), feed.area.value.nearbyTransitState)
        advanceUntilIdle()

        feed.moveTo(fixAt(HelsinkiCenter.north(meters = 790 + 810)))
        assertEquals(NearbyTransitUiState.Loading, feed.area.value.nearbyTransitState)
        assertEquals(emptyList<Any>(), feed.area.value.visibleItems)
    }

    @Test
    fun platforms_areGroupedIntoTheirStationBeforeFiltering() = runTest {
        fun platform(id: String, mode: TransitMode, distance: Int) = sampleNearbyTransitItem(
            location = sampleTransitLocation(id = id, modes = setOf(mode)),
            walkingDistanceMeters = distance,
            parentStation = kamppiStation(),
        )
        val feed = createFeed(
            FakeNearbyTransitRepository(
                defaultResponse = Result.success(
                    NearbyTransitData(
                        listOf(
                            sampleNearbyTransitItem(lasipalatsiStop(), walkingDistanceMeters = 210),
                            platform("HSL:1040201", TransitMode.BUS, distance = 140),
                            platform("HSL:1040202", TransitMode.TRAM, distance = 160),
                        ),
                    ),
                ),
            ),
        )
        feed.load(forceRefresh = false)
        advanceUntilIdle()

        val station = feed.area.value.visibleItems.first()
        assertEquals(listOf(kamppiStation().id, lasipalatsiStop().id), feed.visibleIds())
        assertEquals(setOf(TransitMode.METRO, TransitMode.BUS, TransitMode.TRAM), station.location.modes)

        feed.selectMode(TransitMode.METRO)
        assertEquals(listOf(kamppiStation().id), feed.visibleIds())
    }

    @Test
    fun selection_survivesFilteringOnlyWhileItsStopIsVisible() = runTest {
        val feed = createFeed()
        feed.load(forceRefresh = false)
        advanceUntilIdle()
        feed.selectStop(lasipalatsiStop().id)

        feed.selectMode(TransitMode.TRAM)
        assertEquals(lasipalatsiStop().id, feed.area.value.selectedStopId)

        feed.selectMode(TransitMode.METRO)
        assertNull(feed.area.value.selectedStopId)

        feed.selectMode(TransitMode.METRO)
        assertNull(feed.area.value.modeFilter)
    }

    private fun TestScope.createFeed(repository: FakeNearbyTransitRepository = nearby) = ExploreAreaFeed(
        scope = this,
        nearbyTransitRepository = repository,
        territoryRepository = territories,
        dispatchers = testExploreDispatchers(),
    )

    private fun ExploreAreaFeed.visibleIds() = area.value.visibleItems.map { it.location.id }

    private fun GeoPoint.north(meters: Int) = copy(latitude = latitude + meters / 111_195.0)
}

private class CountingTerritoryRepository(
    private val delegate: TerritoryRepository = FakeTerritoryRepository(sampleHelsinkiTerritories()),
) : TerritoryRepository by delegate {
    val located = mutableListOf<GeoPoint>()

    override suspend fun locateInServiceArea(position: GeoPoint): ServiceAreaPosition? {
        located += position
        return delegate.locateInServiceArea(position)
    }
}
