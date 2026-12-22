package com.proj.hslnav.navigation

import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.feature.explore.navigation.ExploreDestination
import com.proj.hslnav.feature.journey.navigation.JourneyHistoryDestination
import com.proj.hslnav.feature.profile.navigation.ProfileDestination
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HslNavNavigationPolicyTest {

    @Serializable
    private data object FullScreenRecordingRoute

    @Serializable
    private data class FullScreenRevealRoute(val journeyId: String)

    @Test
    fun topLevelDestinations_coverEveryBottomTabWithUniqueRoutes() {
        val mappedDestinations = HslNavBottomTab.entries.map(TopLevelDestination::fromTab)

        assertEquals(HslNavBottomTab.entries.size, TopLevelDestination.entries.size)
        assertEquals(TopLevelDestination.entries, mappedDestinations)
        assertEquals(
            TopLevelDestination.entries.size,
            TopLevelDestination.entries.map { it.routeClass }.toSet().size,
        )
    }

    @Test
    fun topLevelDestinations_resolveFromRouteClass() {
        assertEquals(
            TopLevelDestination.Explore,
            TopLevelDestination.fromRouteClass(ExploreDestination::class),
        )
        assertEquals(
            TopLevelDestination.Journeys,
            TopLevelDestination.fromRouteClass(JourneyHistoryDestination::class),
        )
        assertEquals(
            TopLevelDestination.Profile,
            TopLevelDestination.fromRouteClass(ProfileDestination::class),
        )
        assertNull(TopLevelDestination.fromRouteClass(FullScreenRecordingRoute::class))
        assertNull(TopLevelDestination.fromRouteClass(FullScreenRevealRoute::class))
    }

    @Test
    fun bottomBarPolicy_showsForTopLevelAndInitialFrameOnly() {
        assertTrue(HslNavBottomBarPolicy.shouldShowBottomBarForRoute(null))
        assertTrue(HslNavBottomBarPolicy.shouldShowBottomBarForRoute(ExploreDestination::class))
        assertTrue(HslNavBottomBarPolicy.shouldShowBottomBarForRoute(JourneyHistoryDestination::class))
        assertTrue(HslNavBottomBarPolicy.shouldShowBottomBarForRoute(ProfileDestination::class))
        assertFalse(HslNavBottomBarPolicy.shouldShowBottomBarForRoute(FullScreenRecordingRoute::class))
        assertFalse(HslNavBottomBarPolicy.shouldShowBottomBarForRoute(FullScreenRevealRoute::class))
    }

    @Test
    fun tabRoutes_roundTripThroughKotlinSerialization() {
        val journeysJson = Json.encodeToString(JourneyHistoryDestination.serializer(), JourneyHistoryDestination)
        val profileJson = Json.encodeToString(ProfileDestination.serializer(), ProfileDestination)

        assertEquals(
            JourneyHistoryDestination,
            Json.decodeFromString(JourneyHistoryDestination.serializer(), journeysJson),
        )
        assertEquals(
            ProfileDestination,
            Json.decodeFromString(ProfileDestination.serializer(), profileJson),
        )
    }
}
