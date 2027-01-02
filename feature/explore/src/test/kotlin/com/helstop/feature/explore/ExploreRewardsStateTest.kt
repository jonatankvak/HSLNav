package com.helstop.feature.explore

import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.maps.TerritoryOverlay
import com.helstop.core.maps.TerritoryOverlayStatus
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.JourneyRide
import com.helstop.core.model.JourneyRideVehicle
import com.helstop.core.model.JourneySource
import com.helstop.core.model.JourneyVisitedStop
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.RejectedRide
import com.helstop.core.model.RideRejectionReason
import com.helstop.core.model.RideVehicle
import com.helstop.core.model.Territory
import com.helstop.core.model.TerritoryPolygon
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreRewardsStateTest {

    private val central = territory("central", "Central Helsinki", milestone = 3, claim = 8, latBase = 60.16)
    private val kallio = territory("kallio", "Kallio & Sörnäinen", milestone = 2, claim = 5, latBase = 60.18)
    private val suomenlinna =
        territory("suomenlinna", "Suomenlinna & Islands", milestone = 1, claim = 3, latBase = 60.14)
    private val territories = listOf(central, kallio, suomenlinna)

    @Test
    fun normalJourney_withOnlyNewStopsHasNoRowsAndExactHeaderCopy() {
        // Prior journey already unlocked First Ride, Take your first journey, Discover 3 stops, Central explored.
        val prior = journey(
            id = "prior",
            startedAt = 1_000L,
            stops = listOf(centralStop(1), centralStop(2), centralStop(3)),
            rides = listOf(tramRide("3")),
        )
        // Visits 1 known stop + 2 new stops in Central Helsinki (5 stops total, no new unlocks).
        val current = journey(
            id = "current",
            startedAt = 20_000L,
            stops = listOf(centralStop(3), centralStop(4), centralStop(5)),
            rides = listOf(tramRide("3")),
        )

        val state = buildState(priorJourneys = listOf(prior), current = current)

        assertEquals("2 new stops", state.title)
        assertEquals("Tram 3 · 3 stops in all", state.subtitle)
        assertEquals(20, state.totalXp)
        assertEquals(20, state.baseXp)
        assertTrue(state.rows.isEmpty())
        assertRowsAddUpToHeader(state)
        assertEquals("Central Helsinki", state.featuredTerritory?.name)
        assertEquals(3, state.featuredTerritory?.previousDiscoveredCount)
        assertEquals(5, state.featuredTerritory?.newDiscoveredCount)
        // No territory reached milestone or claim, so none lights up in gold.
        assertTrue(state.highlightedTerritories.none { it.status == TerritoryOverlayStatus.HIGHLIGHTED })
    }

    @Test
    fun firstJourney_ordersTerritoriesThenAchievementsThenGroupedChallengesAndAddsUp() {
        val first = journey(
            id = "first",
            startedAt = 1_000L,
            stops = listOf(centralStop(1), centralStop(2), centralStop(3)),
            rides = listOf(tramRide("3")),
        )

        val state = buildState(priorJourneys = emptyList(), current = first)

        // 30 (stops) + 25 (Central explored) + 25 (First Ride) + 20+25+35 (3 challenges) = 160 XP -> Level 3!
        assertEquals("Level 3!", state.title)
        assertEquals("3 new stops · tram 3", state.subtitle)
        assertEquals(160, state.totalXp)
        assertEquals(30, state.baseXp)
        assertEquals(
            listOf(
                ExploreRewardRowKind.TERRITORY_EXPLORED,
                ExploreRewardRowKind.ACHIEVEMENT,
                ExploreRewardRowKind.CHALLENGE,
            ),
            state.rows.map(ExploreRewardRow::kind),
        )
        assertEquals("Central Helsinki", state.rows[0].title)
        assertEquals("Territory explored", state.rows[0].subtitle)
        assertEquals(25, state.rows[0].xp)

        assertEquals("First Ride", state.rows[1].title)
        assertEquals("Achievement", state.rows[1].subtitle)
        assertEquals(25, state.rows[1].xp)

        assertEquals("3 challenges done", state.rows[2].title)
        assertEquals("Your first journey, 3 stops, and a territory", state.rows[2].subtitle)
        assertEquals(80, state.rows[2].xp)

        assertRowsAddUpToHeader(state)
        assertEquals(
            TerritoryOverlayStatus.HIGHLIGHTED,
            state.highlightedTerritories.first { it.id == "central" }.status,
        )
        assertEquals(
            TerritoryOverlayStatus.UNCLAIMED,
            state.preJourneyTerritories.first { it.id == "central" }.status,
        )
    }

    @Test
    fun bigJourney_levelsUpExploresTerritoryAndCompletesSingleChallenge() {
        val prior = journey(
            id = "prior",
            startedAt = 1_000L,
            stops = listOf(
                centralStop(1),
                centralStop(2),
                centralStop(3),
                centralStop(4),
                kallioStop(1),
            ),
            rides = listOf(tramRide("3")),
        )
        val current = journey(
            id = "current",
            startedAt = 20_000L,
            stops = listOf(centralStop(4), centralStop(5), kallioStop(1), kallioStop(2), kallioStop(3)),
            rides = listOf(tramRide("3")),
        )

        val state = buildState(priorJourneys = listOf(prior), current = current)

        // 3 new stops (30) + Kallio explored (25) + Discover 8 stops (40) = 95 XP -> Level 4!
        assertEquals("Level 4!", state.title)
        assertEquals("3 new stops · tram 3", state.subtitle)
        assertEquals(95, state.totalXp)
        assertEquals(2, state.rows.size)
        assertEquals("Kallio & Sörnäinen", state.rows[0].title)
        assertEquals("Territory explored", state.rows[0].subtitle)
        assertEquals(25, state.rows[0].xp)
        assertEquals("Discover 8 stops", state.rows[1].title)
        assertEquals("Challenge done", state.rows[1].subtitle)
        assertEquals(40, state.rows[1].xp)
        assertRowsAddUpToHeader(state)
        assertEquals("Kallio & Sörnäinen", state.featuredTerritory?.name)
        assertEquals(1, state.featuredTerritory?.previousDiscoveredCount)
        assertEquals(3, state.featuredTerritory?.newDiscoveredCount)
        assertEquals(
            TerritoryOverlayStatus.HIGHLIGHTED,
            state.highlightedTerritories.first { it.id == "kallio" }.status,
        )
    }

    @Test
    fun territoryExploredAndClaimedInSameJourney_foldsIntoOneClaimedRowWithCombinedXp() {
        val prior = journey(
            id = "prior",
            startedAt = 1_000L,
            stops = listOf(centralStop(1), centralStop(2), centralStop(3)),
            rides = listOf(tramRide("3")),
        )
        // Visiting 3 new stops in Suomenlinna hits Milestone (1, +25) AND Claim (3, +100) in one journey!
        val ferry = journey(
            id = "ferry",
            startedAt = 20_000L,
            stops = listOf(suomenlinnaStop(1), suomenlinnaStop(2), suomenlinnaStop(3)),
            rides = listOf(ride(TransitMode.FERRY, "19")),
        )

        val state = buildState(priorJourneys = listOf(prior), current = ferry)

        val territoryRows = state.rows.filter { it.isTerritoryRow }
        assertEquals(1, territoryRows.size)
        assertEquals(ExploreRewardRowKind.TERRITORY_CLAIMED, territoryRows.single().kind)
        assertEquals("Suomenlinna & Islands", territoryRows.single().title)
        assertEquals("Territory claimed", territoryRows.single().subtitle)
        assertEquals(125, territoryRows.single().xp)
        // Territory achievements must never also appear as Achievement rows.
        assertTrue(state.rows.none { it.kind == ExploreRewardRowKind.ACHIEVEMENT && it.title.contains("Suomenlinna") })
        assertRowsAddUpToHeader(state)
        assertEquals("Suomenlinna & Islands", state.featuredTerritory?.name)
    }

    @Test
    fun nothingNewJourney_awards5XpWithNoRowsAndKeepsJourneyTerritoryInHud() {
        val prior = journey(
            id = "prior",
            startedAt = 1_000L,
            stops = listOf(centralStop(1), centralStop(2), centralStop(3)),
            rides = listOf(tramRide("3")),
        )
        val repeat = journey(
            id = "repeat",
            startedAt = 20_000L,
            stops = listOf(centralStop(1), centralStop(2), centralStop(3)),
            rides = listOf(tramRide("3")),
        )

        val state = buildState(priorJourneys = listOf(prior), current = repeat)

        assertEquals("No new stops this time", state.title)
        assertEquals("You knew all 3. Riding still counts.", state.subtitle)
        assertEquals(5, state.baseXp)
        assertEquals(5, state.totalXp)
        assertTrue(state.rows.isEmpty())
        assertFalse(state.hasCelebration)
        assertRowsAddUpToHeader(state)
        assertNotNull(state.featuredTerritory)
        assertEquals("Central Helsinki", state.featuredTerritory?.name)
        assertEquals(3, state.featuredTerritory?.previousDiscoveredCount)
        assertEquals(3, state.featuredTerritory?.newDiscoveredCount)
    }

    @Test
    fun droppedRides_appearLastWithNoXpAndExactReasonCopy() {
        val prior = journey(
            id = "prior",
            startedAt = 1_000L,
            stops = listOf(centralStop(1), centralStop(2), centralStop(3)),
            rides = listOf(tramRide("3")),
        )
        val current = journey(
            id = "current",
            startedAt = 20_000L,
            stops = listOf(centralStop(3), centralStop(4), centralStop(5)),
            rides = listOf(tramRide("3")),
        )
        val rejected = listOf(
            RejectedRide(
                vehicle = RideVehicle(
                    id = LiveVehicleId(1, 24),
                    mode = TransitMode.BUS,
                    routeId = "HSL:1024",
                    routeName = "24",
                    directionId = 0,
                    tripId = "trip-24",
                    serviceDate = LocalDate.of(2027, 1, 2),
                ),
                reason = RideRejectionReason.STILL_ON_BOARD,
                startedAtEpochMillis = 25_000L,
                endedAtEpochMillis = 29_000L,
            ),
            RejectedRide(
                vehicle = null,
                reason = RideRejectionReason.NEVER_MATCHED_ONLINE,
                startedAtEpochMillis = 30_000L,
                endedAtEpochMillis = 35_000L,
            ),
        )

        val state = buildState(priorJourneys = listOf(prior), current = current, rejected = rejected)

        assertEquals(2, state.rows.size)
        assertEquals(ExploreRewardRowKind.DROPPED_RIDE, state.rows[0].kind)
        assertEquals("Bus 24 didn't count", state.rows[0].title)
        assertEquals("You finished while the bus was between stops.", state.rows[0].subtitle)
        assertEquals(null, state.rows[0].xp)

        assertEquals(ExploreRewardRowKind.DROPPED_RIDE, state.rows[1].kind)
        assertEquals("One ride didn't count", state.rows[1].title)
        assertEquals("You were offline, so we couldn't tell which vehicle it was.", state.rows[1].subtitle)
        assertEquals(null, state.rows[1].xp)

        assertRowsAddUpToHeader(state)
    }

    @Test
    fun scrollViewportHeight_trimsOverflowingListSoLastVisibleRowIsCutInHalf() {
        val tops = intArrayOf(0, 67, 134, 201, 268)
        val heights = intArrayOf(67, 67, 67, 67, 67)
        val naturalHeight = 335

        // Everything fits -> keep full natural height.
        assertEquals(naturalHeight, computeScrollViewportHeight(naturalHeight, 400, tops, heights))

        // Lands almost flush on 4 rows (5/67 < 25%) -> trims to half of 4th row (201 + 33 = 234).
        assertEquals(234, computeScrollViewportHeight(naturalHeight, 273, tops, heights))

        // Almost shows full 4th row (visible fraction = 60/67 > 75%) -> trims to half of 4th row (201 + 33 = 234).
        assertEquals(234, computeScrollViewportHeight(naturalHeight, 261, tops, heights))

        // Already cuts 4th row near middle (visible fraction = 34/67 = 51%) -> leaves maxRowsHeight unchanged.
        assertEquals(235, computeScrollViewportHeight(naturalHeight, 235, tops, heights))

        // Tall first row almost filling maxRowsHeight (lastIndex == 0, 90/100 > 75%) -> trims to half of first row.
        assertEquals(50, computeScrollViewportHeight(200, 90, intArrayOf(0, 100), intArrayOf(100, 100)))
    }

    private fun assertRowsAddUpToHeader(state: ExploreRewardsUiState.Ready) {
        val rowsXp = state.rows.sumOf { it.xp ?: 0 }
        assertEquals(
            "Header XP must equal stop/repeat base XP (${state.baseXp}) + rows XP ($rowsXp)",
            state.totalXp,
            state.baseXp + rowsXp,
        )
    }

    private fun buildState(
        priorJourneys: List<Journey>,
        current: Journey,
        rejected: List<RejectedRide> = emptyList(),
    ): ExploreRewardsUiState.Ready {
        val all = priorJourneys + current
        val reveal = checkNotNull(ProgressionEngine.deriveReveal(current.id, all, territories, emptyList()))
        val progression = ProgressionEngine.derive(all, territories, emptyList())
        val overlays = progression.territoryProgress.map { progress ->
            TerritoryOverlay(
                id = progress.territory.id,
                name = progress.territory.name,
                rings = progress.territory.polygons.map { it.exteriorRing },
                status = when {
                    progress.isClaimed -> TerritoryOverlayStatus.CLAIMED
                    progress.discoveredCount > 0 -> TerritoryOverlayStatus.IN_PROGRESS
                    else -> TerritoryOverlayStatus.UNCLAIMED
                },
            )
        }
        return buildExploreRewardsReady(
            reveal = reveal,
            rejectedRides = rejected,
            progression = progression,
            territoryOverlays = overlays,
        )
    }

    private fun territory(id: String, name: String, milestone: Int, claim: Int, latBase: Double) = Territory(
        id = id,
        name = name,
        description = name,
        targetDiscoveryCount = milestone,
        claimDiscoveryCount = claim,
        polygons = listOf(
            TerritoryPolygon(
                exteriorRing = listOf(
                    GeoPoint(latBase, 24.92),
                    GeoPoint(latBase + 0.019, 24.92),
                    GeoPoint(latBase + 0.019, 24.97),
                    GeoPoint(latBase, 24.97),
                ),
            ),
        ),
    )

    private fun centralStop(n: Int) = stop("central-$n", "Central $n", GeoPoint(60.165 + n * 0.001, 24.94))

    private fun kallioStop(n: Int) = stop("kallio-$n", "Kallio $n", GeoPoint(60.185 + n * 0.001, 24.95))

    private fun suomenlinnaStop(n: Int) = stop("suomi-$n", "Suomenlinna $n", GeoPoint(60.145 + n * 0.001, 24.95))

    private fun stop(id: String, name: String, pos: GeoPoint) = JourneyVisitedStop(
        stopId = id,
        stopName = name,
        stopPosition = pos,
        stopKind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.TRAM),
        visitedAtEpochMillis = 2_000L,
    )

    private fun tramRide(route: String) = ride(TransitMode.TRAM, route)

    private fun ride(mode: TransitMode, route: String) = JourneyRide(
        vehicle = JourneyRideVehicle(
            mode = mode,
            routeId = "HSL:$route",
            routeName = route,
            directionId = 0,
            tripId = "trip-$route",
            serviceDate = LocalDate.of(2027, 1, 2),
        ),
        boardingStopId = "from",
        boardedAtEpochMillis = 1_000L,
        exitStopId = "to",
        exitedAtEpochMillis = 10_000L,
        mode = mode,
    )

    private fun journey(
        id: String,
        startedAt: Long,
        stops: List<JourneyVisitedStop>,
        rides: List<JourneyRide>,
    ) = Journey(
        id = id,
        title = id,
        source = JourneySource.LIVE_GPS,
        startedAtEpochMillis = startedAt,
        finishedAtEpochMillis = startedAt + 10_000L,
        visitedStops = stops,
        path = stops.mapIndexed { idx, s -> JourneyPathPoint(s.stopPosition, startedAt + idx * 1_000L) },
        rides = rides,
    )
}
