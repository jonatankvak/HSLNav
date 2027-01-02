package com.helstop.core.data.progression

import com.helstop.core.data.catalog.BundledModeStopCatalogAssetSource
import com.helstop.core.data.territory.BundledTerritoryAssetSource
import com.helstop.core.data.territory.DefaultTerritoryRepository
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.JourneyRewards
import com.helstop.core.model.JourneySource
import com.helstop.core.model.JourneyVisitedStop
import com.helstop.core.model.ModeStopCatalog
import com.helstop.core.model.ModeStopCatalogSource
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.TerritoryReward
import com.helstop.core.model.TrackedMode
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionEngineTest {
    private val territories = runBlocking {
        DefaultTerritoryRepository(BundledTerritoryAssetSource(Dispatchers.Unconfined)).getTerritories()
    }
    private val bundledCatalogAssetSource = BundledModeStopCatalogAssetSource(Dispatchers.Unconfined)
    private val modeStopCatalogs = TrackedMode.entries.map { mode ->
        ModeStopCatalog(
            mode = mode,
            locations = runBlocking { bundledCatalogAssetSource.getCatalogLocations(mode) },
            updatedAtEpochMillis = 0L,
            source = ModeStopCatalogSource.OFFLINE_FALLBACK,
        )
    }

    @Test
    fun emptyJourneysProduceInitialLevelOneAndFirstSuggestedChallenge() {
        val progression = ProgressionEngine.derive(
            journeys = emptyList(),
            territories = territories,
            modeStopCatalogs = modeStopCatalogs,
        )

        assertEquals(0, progression.journeysCount)
        assertEquals(0, progression.discoveredLocationCount)
        assertEquals(0, progression.totalXp)
        assertEquals(1, progression.level.level)
        assertEquals(0, progression.level.currentLevelMinXp)
        assertEquals(50, progression.level.nextLevelMinXp)
        assertEquals(0, progression.unlockedAchievementsCount)
        assertEquals(ProgressionEngine.CHALLENGE_FIRST_JOURNEY, progression.activeSuggestedChallenge?.id)
        assertEquals(30, progression.modeProgress.first { it.mode == TrackedMode.METRO }.totalCount)
        assertEquals(0, progression.modeProgress.first { it.mode == TrackedMode.METRO }.discoveredCount)
    }

    @Test
    fun childStopsGroupUnderParentStationOnceWhilePreservingExactStopIds() {
        val kamppiPlatform1 = JourneyVisitedStop(
            stopId = "HSL:1040601",
            stopName = "Kamppi platform 1",
            stopPosition = GeoPoint(60.1689, 24.9317),
            stopKind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.METRO),
            visitedAtEpochMillis = 1_000L,
            parentStationId = "HSL:1000102",
            parentStationName = "Kamppi",
            parentStationPosition = GeoPoint(60.1689, 24.9317),
        )
        val kamppiPlatform2 = JourneyVisitedStop(
            stopId = "HSL:1040602",
            stopName = "Kamppi platform 2",
            stopPosition = GeoPoint(60.1690, 24.9318),
            stopKind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.BUS),
            visitedAtEpochMillis = 1_200L,
            parentStationId = "HSL:1000102",
            parentStationName = "Kamppi",
            parentStationPosition = GeoPoint(60.1689, 24.9317),
        )
        val journey = journey(
            id = "j-1",
            startedAt = 1_000L,
            finishedAt = 2_000L,
            stops = listOf(kamppiPlatform1, kamppiPlatform2),
        )

        val progression = ProgressionEngine.derive(listOf(journey), territories, modeStopCatalogs)

        assertEquals(1, progression.discoveredLocationCount)
        val kamppi = progression.discoveries.getValue("HSL:1000102")
        assertEquals("Kamppi", kamppi.location.name)
        assertEquals(TransitLocationKind.STATION, kamppi.location.kind)
        assertEquals(setOf(TransitMode.METRO, TransitMode.BUS), kamppi.location.modes)
        assertEquals(setOf("HSL:1040601", "HSL:1040602"), kamppi.exactStopIds)
        assertEquals("central-helsinki", kamppi.territoryId)
        assertEquals(1, kamppi.visitCount)

        // 1 discovery (10 XP) + First Ride achievement (25 XP) + First Journey challenge (20 XP) = 55 XP -> Level 2!
        assertEquals(55, progression.totalXp)
        assertEquals(2, progression.level.level)
        assertEquals(1, progression.modeProgress.first { it.mode == TrackedMode.METRO }.discoveredCount)
    }

    @Test
    fun journeyHistoryIsNewestFirstAndItsXpAddsUpToTheTotal() {
        val kamppi = metroStationStop("HSL:1020601", "HSL:1000002", "Kamppi", 60.1689, 24.9317, 1_000L)
        val firstJourney = journey("j-1", 1_000L, 2_000L, listOf(kamppi))
        val repeatJourney = journey("j-2", 3_000L, 4_000L, listOf(kamppi.copy(visitedAtEpochMillis = 3_100L)))
        val journeys = listOf(repeatJourney, firstJourney)

        val history = ProgressionEngine.deriveHistory(journeys, territories)

        assertEquals(
            listOf(repeatJourney to 5, firstJourney to 55),
            history.map { it.journey to it.xpEarned },
        )
        assertEquals(
            ProgressionEngine.derive(journeys, territories, modeStopCatalogs).totalXp,
            history.sumOf(JourneyHistoryEntry::xpEarned),
        )
        assertEquals(
            emptyList<JourneyHistoryEntry>(),
            ProgressionEngine.deriveHistory(emptyList(), territories),
        )
    }

    @Test
    fun repeatRideEarnsRepeatJourneyXpWithoutDoubleCountingDiscoveries() {
        val kamppi = metroStationStop("HSL:1040601", "HSL:1000102", "Kamppi", 60.1689, 24.9317, 1_000L)
        val firstJourney = journey("j-1", 1_000L, 2_000L, listOf(kamppi))
        val repeatJourney = journey(
            "j-2",
            3_000L,
            4_000L,
            listOf(kamppi.copy(stopId = "HSL:1040602", visitedAtEpochMillis = 3_100L)),
        )

        val reward = ProgressionEngine.summarizeJourneyRewards(
            priorJourneys = listOf(firstJourney),
            acceptedJourney = repeatJourney,
            territories = territories,
            modeStopCatalogs = modeStopCatalogs,
        )

        assertTrue(reward.newlyDiscoveredLocations.isEmpty())
        assertEquals(listOf("HSL:1000102"), reward.repeatVisitLocations.map { it.id })
        assertEquals(0, reward.discoveryXp)
        assertEquals(ProgressionEngine.REPEAT_JOURNEY_XP, reward.repeatJourneyXp)
        assertEquals(5, reward.totalXpEarned)
        assertTrue(reward.updatedTerritories.isEmpty())
        assertTrue(reward.newlyUnlockedAchievements.isEmpty())
        assertTrue(reward.completedChallenges.isEmpty())
    }

    @Test
    fun territoryAchievementsAndSuggestedChallengeLadderAdvanceDeterministically() {
        // Journey 1: 3 stations in Central Helsinki -> unlocks First Ride, Explore Central Helsinki,
        // and completes challenges 1 (first journey), 2 (discover 3), 3 (reach territory milestone).
        val centralJourney = journey(
            id = "j-central",
            startedAt = 1_000L,
            finishedAt = 2_000L,
            stops = listOf(
                metroStationStop("HSL:1040601", "HSL:1000102", "Kamppi", 60.1689, 24.9317, 1_100L),
                metroStationStop("HSL:1020601", "HSL:1000103", "Rautatientori", 60.1712, 24.9414, 1_400L),
                metroStationStop("HSL:1201601", "HSL:1000101", "Ruoholahti", 60.1632, 24.9154, 1_800L),
            ),
        )
        val afterFirst = ProgressionEngine.derive(listOf(centralJourney), territories, modeStopCatalogs)

        val centralProgress = afterFirst.territoryProgress.first { it.territory.id == "central-helsinki" }
        assertEquals(3, centralProgress.discoveredCount)
        assertTrue(centralProgress.isMilestoneReached)
        assertFalse(centralProgress.isClaimed)
        assertNotNull(
            afterFirst.achievements
                .first { it.id == ProgressionEngine.territoryExploreAchievementId("central-helsinki") }
                .unlockedAtEpochMillis,
        )
        assertEquals(
            ProgressionEngine.CHALLENGE_TWO_TERRITORIES,
            afterFirst.activeSuggestedChallenge?.id,
        )

        // Journey 2: Suomenlinna ferry pier (target=1, claim=3) + 2 more piers in Suomenlinna -> claims Suomenlinna!
        val islandJourney = journey(
            id = "j-island",
            startedAt = 5_000L,
            finishedAt = 6_000L,
            stops = listOf(
                standaloneStop("HSL:1520702", "Suomenlinna (päälaituri)", 60.1489, 24.9841, TransitMode.FERRY, 5_100L),
                standaloneStop(
                    "HSL:1520703",
                    "Suomenlinna (huoltolaituri)",
                    60.1465,
                    24.9912,
                    TransitMode.FERRY,
                    5_300L,
                ),
                standaloneStop("HSL:1080702", "Kruunuvuorenranta", 60.1665, 25.0125, TransitMode.FERRY, 5_600L),
            ),
        )
        val reward2 = ProgressionEngine.summarizeJourneyRewards(
            priorJourneys = listOf(centralJourney),
            acceptedJourney = islandJourney,
            territories = territories,
            modeStopCatalogs = modeStopCatalogs,
        )

        assertEquals(3, reward2.newlyDiscoveredLocations.size)
        val islandDelta = reward2.updatedTerritories.single()
        assertEquals("suomenlinna-islands", islandDelta.territory.id)
        assertTrue(islandDelta.newlyReachedMilestone)
        assertTrue(islandDelta.newlyClaimed)
        assertTrue(
            reward2.newlyUnlockedAchievements.any {
                it.id == ProgressionEngine.territoryClaimAchievementId("suomenlinna-islands")
            },
        )
        assertEquals(
            reward2.discoveryXp + reward2.repeatJourneyXp + reward2.achievementXp + reward2.challengeXp,
            reward2.totalXpEarned,
        )
        assertEquals(ProgressionEngine.CHALLENGE_DISCOVER_8, reward2.nextSuggestedChallenge?.id)

        // Journey 3: Kallio + East Helsinki stops -> completes Discover 8 and Venture across 4 territories!
        val crossCityJourney = journey(
            id = "j-cross",
            startedAt = 8_000L,
            finishedAt = 9_000L,
            stops = listOf(
                metroStationStop("HSL:1111601", "HSL:1000105", "Hakaniemi", 60.1795, 24.9506, 8_100L),
                metroStationStop("HSL:1453601", "HSL:1000111", "Itäkeskus", 60.2098, 25.0777, 8_500L),
            ),
        )
        val afterThird = ProgressionEngine.derive(
            listOf(centralJourney, islandJourney, crossCityJourney),
            territories,
            modeStopCatalogs,
        )
        // All 7 ladder challenges are now completed (including Claim territory from Suomenlinna)!
        assertEquals(7, afterThird.completedChallenges.size)
        assertNull(afterThird.activeSuggestedChallenge)
        assertTrue(
            afterThird.achievements
                .first { it.id == ProgressionEngine.ACHIEVEMENT_ACROSS_HELSINKI }
                .isUnlocked,
        )
    }

    @Test
    fun offlineCatalogStopsCountOnlyTowardsTheirOwnMode() {
        modeStopCatalogs.forEach { catalog ->
            val visitedStops = catalog.locations.take(3).map { location ->
                standaloneStop(
                    location.id,
                    location.name,
                    location.position.latitude,
                    location.position.longitude,
                    catalog.mode.transitMode,
                    1_500L,
                )
            }
            val progression = ProgressionEngine.derive(
                journeys = listOf(journey("${catalog.mode}", 1_000L, 2_000L, visitedStops)),
                territories = territories,
                modeStopCatalogs = modeStopCatalogs,
            )

            progression.modeProgress.forEach { progress ->
                assertEquals(if (progress.mode == catalog.mode) 3 else 0, progress.discoveredCount)
            }
        }
    }

    @Test
    fun levelCurveScalesMonotonicallyWithExpectedThresholds() {
        assertEquals(1, ProgressionEngine.levelForXp(0).level)
        assertEquals(1, ProgressionEngine.levelForXp(49).level)
        assertEquals(2, ProgressionEngine.levelForXp(50).level)
        assertEquals(2, ProgressionEngine.levelForXp(124).level)
        assertEquals(3, ProgressionEngine.levelForXp(125).level)
        assertEquals(4, ProgressionEngine.levelForXp(225).level)
        assertEquals(5, ProgressionEngine.levelForXp(350).level)
    }

    @Test
    fun trackedNetworkCountsDeduplicateSharedHubsAndExcludeUntrackedBusStops() {
        val sharedHub = com.helstop.core.model.TransitLocation(
            id = "HSL:1000103",
            name = "Rautatientori",
            position = GeoPoint(60.1712, 24.9414),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO, TransitMode.COMMUTER_RAIL),
        )
        val metroOnly = com.helstop.core.model.TransitLocation(
            id = "HSL:1000102",
            name = "Kamppi",
            position = GeoPoint(60.1689, 24.9317),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO),
        )
        val railOnly = com.helstop.core.model.TransitLocation(
            id = "HSL:1000202",
            name = "Pasila",
            position = GeoPoint(60.1986, 24.9336),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.COMMUTER_RAIL),
        )
        val overlappingCatalogs = listOf(
            ModeStopCatalog(
                mode = TrackedMode.METRO,
                locations = listOf(sharedHub, metroOnly),
                updatedAtEpochMillis = 0L,
                source = ModeStopCatalogSource.CACHE,
            ),
            ModeStopCatalog(
                mode = TrackedMode.COMMUTER_RAIL,
                locations = listOf(sharedHub, railOnly),
                updatedAtEpochMillis = 0L,
                source = ModeStopCatalogSource.CACHE,
            ),
        )
        val journey = journey(
            id = "j-hub-and-bus",
            startedAt = 1_000L,
            finishedAt = 2_000L,
            stops = listOf(
                metroStationStop("HSL:1020601", "HSL:1000103", "Rautatientori", 60.1712, 24.9414, 1_100L),
                standaloneStop("HSL:bus-1", "Bus stop 1", 60.1700, 24.9350, TransitMode.BUS, 1_400L),
                standaloneStop("HSL:bus-2", "Bus stop 2", 60.1705, 24.9360, TransitMode.BUS, 1_600L),
                standaloneStop("HSL:bus-3", "Bus stop 3", 60.1710, 24.9370, TransitMode.BUS, 1_800L),
            ),
        )

        val progression = ProgressionEngine.derive(
            journeys = listOf(journey),
            territories = territories,
            modeStopCatalogs = overlappingCatalogs,
        )

        // 4 total personal discoveries (1 hub + 3 bus stops), but only 3 unique tracked-network
        // locations (Rautatientori counted once across Metro + Rail) with 1 discovered.
        assertEquals(4, progression.discoveredLocationCount)
        assertEquals(1, progression.trackedNetworkDiscoveredCount)
        assertEquals(3, progression.trackedNetworkTotalCount)
        assertTrue(progression.trackedNetworkDiscoveredCount <= progression.trackedNetworkTotalCount)
    }

    @Test
    fun singlePassJourneyHistoryMatchesPrefixReplayAcrossAchievementsAndChallenges() {
        val journeys = listOf(
            // Journey 1: 3 stops in Central Helsinki -> First Ride, Explore Central, Challenges 1..3
            journey(
                id = "j-1",
                startedAt = 1_000L,
                finishedAt = 2_000L,
                stops = listOf(
                    metroStationStop("HSL:c1", "HSL:s-c1", "Central 1", 60.1689, 24.9317, 1_100L),
                    metroStationStop("HSL:c2", "HSL:s-c2", "Central 2", 60.1712, 24.9414, 1_200L),
                    metroStationStop("HSL:c3", "HSL:s-c3", "Central 3", 60.1632, 24.9154, 1_300L),
                ),
            ),
            // Journey 2: Repeat of Central 1 -> Repeat XP only
            journey(
                id = "j-2",
                startedAt = 3_000L,
                finishedAt = 4_000L,
                stops = listOf(
                    metroStationStop("HSL:c1b", "HSL:s-c1", "Central 1", 60.1689, 24.9317, 3_100L),
                ),
            ),
            // Journey 3: 3 stops in Suomenlinna -> milestone + claim + Challenge 4 & 7
            journey(
                id = "j-3",
                startedAt = 5_000L,
                finishedAt = 6_000L,
                stops = listOf(
                    standaloneStop("HSL:i1", "Island 1", 60.1489, 24.9841, TransitMode.FERRY, 5_100L),
                    standaloneStop("HSL:i2", "Island 2", 60.1465, 24.9912, TransitMode.FERRY, 5_200L),
                    standaloneStop("HSL:i3", "Island 3", 60.1665, 25.0125, TransitMode.FERRY, 5_300L),
                ),
            ),
            // Journey 4: 4 stops spanning Kallio + East Helsinki -> crosses 10 discoveries, 3 & 4 territories
            journey(
                id = "j-4",
                startedAt = 7_000L,
                finishedAt = 8_000L,
                stops = listOf(
                    standaloneStop("HSL:k1", "Kallio 1", 60.1800, 24.9500, TransitMode.TRAM, 7_100L),
                    standaloneStop("HSL:k2", "Kallio 2", 60.1870, 24.9600, TransitMode.TRAM, 7_200L),
                    standaloneStop("HSL:e1", "East 1", 60.2098, 25.0777, TransitMode.METRO, 7_300L),
                    standaloneStop("HSL:e2", "East 2", 60.2150, 25.0900, TransitMode.METRO, 7_400L),
                ),
            ),
            // Journey 5: 16 stops outside territories (Tampere) -> crosses 25 discoveries (Network Explorer)
            journey(
                id = "j-5",
                startedAt = 9_000L,
                finishedAt = 10_000L,
                stops = (1..16).map { idx ->
                    standaloneStop(
                        "HSL:out-$idx",
                        "Out $idx",
                        61.50 + idx * 0.001,
                        23.76,
                        TransitMode.BUS,
                        9_000L + idx,
                    )
                },
            ),
        )

        // Feed in shuffled order to verify sorting
        val shuffled = listOf(journeys[3], journeys[0], journeys[4], journeys[1], journeys[2])
        val actual = ProgressionEngine.deriveHistory(shuffled, territories)

        val expected = journeys.mapIndexed { index, j ->
            JourneyHistoryEntry(j, rewardsFromScratch(priorJourneys = journeys.take(index), journey = j))
        }.asReversed()

        assertEquals(expected, actual)
        assertEquals(
            ProgressionEngine.derive(journeys, territories, emptyList()).totalXp,
            actual.sumOf(JourneyHistoryEntry::xpEarned),
        )
    }

    @Test
    fun aTerritoryExploredAndClaimedByOneJourneyIsOneRewardWithTheXpOfBoth() {
        val territory = territories.single { it.id == "central-helsinki" }
        val claimingJourney = journey(
            id = "j-1",
            startedAt = 1_000L,
            finishedAt = 2_000L,
            stops = (1..territory.claimDiscoveryCount).map { index ->
                standaloneStop("HSL:$index", "Stop $index", 60.1689, 24.9317, TransitMode.TRAM, 1_000L)
            },
        )

        val rewards = ProgressionEngine.deriveHistory(listOf(claimingJourney), territories).single().rewards

        assertEquals(
            listOf(TerritoryReward(territory.id, territory.name, isClaimed = true, xp = 125)),
            rewards.territories,
        )
        assertTrue(rewards.achievements.none { it.territoryId != null })
    }

    @Test
    fun nextAchievement_waitsForTheLastChallengeAndEndsWithTheLastAchievement() {
        val withoutClaim = progressionWith(CENTRAL to 3, ISLANDS to 1, KALLIO to 1, PASILA to 4)
        assertEquals(ProgressionEngine.CHALLENGE_CLAIM_TERRITORY, withoutClaim.activeSuggestedChallenge?.id)
        assertNull(withoutClaim.nextAchievement)

        val everything = progressionWith(*territories.map { it.id to it.claimDiscoveryCount }.toTypedArray())
        assertNull(everything.activeSuggestedChallenge)
        assertEquals(everything.achievements.size, everything.unlockedAchievementsCount)
        assertNull(everything.nextAchievement)
    }

    @Test
    fun nextAchievement_needsTheFewestStops() {
        // Explore Kallio needs 1. Getting Around and Claim Pasila need 2, although their tiers are higher.
        assertNextAchievement(
            ProgressionEngine.territoryExploreAchievementId(KALLIO),
            ISLANDS to 3,
            KALLIO to 1,
            PASILA to 3,
            EAST to 1,
        )
    }

    @Test
    fun nextAchievement_hasTheHighestTierWhenSeveralNeedTheSameNumber() {
        // Two more stops also explore Central Helsinki, and unlock Getting Around, which is silver.
        assertNextAchievement(
            ProgressionEngine.territoryClaimAchievementId(PASILA),
            ISLANDS to 3,
            CENTRAL to 1,
            PASILA to 3,
            EAST to 1,
        )
    }

    @Test
    fun nextAchievement_isTheFirstOneInTheListWhenTheTiersAreAlsoTheSame() {
        // Kallio, Pasila, West Helsinki, and Vantaa all need two stops to be explored.
        assertNextAchievement(
            ProgressionEngine.territoryExploreAchievementId(KALLIO),
            ISLANDS to 3,
            CENTRAL to 3,
            EAST to 3,
            ESPOO to 3,
        )
    }

    private fun assertNextAchievement(expectedId: String, vararg stopsByTerritory: Pair<String, Int>) {
        val progression = progressionWith(*stopsByTerritory)
        assertNull("Every challenge has to be complete", progression.activeSuggestedChallenge)
        assertEquals(expectedId, progression.nextAchievement?.id)
    }

    /** One **Journey** that discovered this many stops in each **Territory**. */
    private fun progressionWith(vararg stopsByTerritory: Pair<String, Int>): PlayerProgression {
        val stops = stopsByTerritory.flatMap { (territoryId, count) ->
            val position = PositionsInTerritories.getValue(territoryId)
            List(count) { index ->
                val id = "HSL:$territoryId-$index"
                standaloneStop(id, id, position.latitude, position.longitude, TransitMode.BUS, 1_000L)
            }
        }
        val progression = ProgressionEngine.derive(
            journeys = listOf(journey(id = "j-1", startedAt = 1_000L, finishedAt = 2_000L, stops = stops)),
            territories = territories,
            modeStopCatalogs = emptyList(),
        )
        assertEquals(
            stopsByTerritory.toMap(),
            progression.territoryProgress.filter { it.discoveredCount > 0 }
                .associate { it.territory.id to it.discoveredCount },
        )
        return progression
    }

    /** What the reveal of [journey] shows, which is derived twice from all **Journeys** up to it. */
    private fun rewardsFromScratch(priorJourneys: List<Journey>, journey: Journey): JourneyRewards {
        val summary = ProgressionEngine.summarizeJourneyRewards(
            priorJourneys = priorJourneys,
            acceptedJourney = journey,
            territories = territories,
            modeStopCatalogs = emptyList(),
        )
        return JourneyRewards(
            newLocationIds = summary.newlyDiscoveredLocations.mapTo(hashSetOf()) { it.id },
            discoveryXp = summary.discoveryXp,
            repeatJourneyXp = summary.repeatJourneyXp,
            territories = summary.updatedTerritories
                .filter { it.newlyReachedMilestone || it.newlyClaimed }
                .map { delta ->
                    TerritoryReward(
                        territoryId = delta.territory.id,
                        territoryName = delta.territory.name,
                        isClaimed = delta.newlyClaimed,
                        xp = summary.newlyUnlockedAchievements
                            .filter { it.territoryId == delta.territory.id }
                            .sumOf { it.xpReward },
                    )
                },
            achievements = summary.newlyUnlockedAchievements.filter { it.territoryId == null },
            challenges = summary.completedChallenges,
        )
    }

    @Test
    fun deriveJourneyHistoryHandlesLargeJourneyCountInSinglePass() {
        val journeys = (1..500).map { index ->
            val stopId = if (index % 5 == 0) "HSL:repeat-hub" else "HSL:stop-$index"
            journey(
                id = "j-$index",
                startedAt = index * 10_000L,
                finishedAt = index * 10_000L + 5_000L,
                stops = listOf(
                    standaloneStop(
                        stopId = stopId,
                        name = "Stop $stopId",
                        lat = 60.1689,
                        lon = 24.9317,
                        mode = TransitMode.TRAM,
                        visitedAt = index * 10_000L + 1_000L,
                    ),
                ),
            )
        }

        val history = ProgressionEngine.deriveHistory(journeys.asReversed(), territories)

        assertEquals(500, history.size)
        assertEquals("j-500", history.first().journey.id)
        assertEquals("j-1", history.last().journey.id)
        assertEquals(
            ProgressionEngine.derive(journeys, territories, emptyList()).totalXp,
            history.sumOf(JourneyHistoryEntry::xpEarned),
        )
    }
}

private const val CENTRAL = "central-helsinki"
private const val ISLANDS = "suomenlinna-islands"
private const val KALLIO = "kallio-sornainen"
private const val PASILA = "pasila-vallila"
private const val WEST = "west-helsinki"
private const val EAST = "east-helsinki"
private const val ESPOO = "espoo-tapiola"
private const val VANTAA = "vantaa"

private val PositionsInTerritories = mapOf(
    CENTRAL to GeoPoint(60.1689, 24.9317),
    ISLANDS to GeoPoint(60.1489, 24.9841),
    KALLIO to GeoPoint(60.1795, 24.9506),
    PASILA to GeoPoint(60.1989, 24.9335),
    WEST to GeoPoint(60.1596, 24.8787),
    EAST to GeoPoint(60.2098, 25.0777),
    ESPOO to GeoPoint(60.1757, 24.8044),
    VANTAA to GeoPoint(60.2925, 25.0441),
)

private fun metroStationStop(
    childStopId: String,
    parentId: String,
    name: String,
    lat: Double,
    lon: Double,
    visitedAt: Long,
): JourneyVisitedStop = JourneyVisitedStop(
    stopId = childStopId,
    stopName = "$name platform",
    stopPosition = GeoPoint(lat, lon),
    stopKind = TransitLocationKind.STOP,
    modes = setOf(TransitMode.METRO),
    visitedAtEpochMillis = visitedAt,
    parentStationId = parentId,
    parentStationName = name,
    parentStationPosition = GeoPoint(lat, lon),
)

private fun standaloneStop(
    stopId: String,
    name: String,
    lat: Double,
    lon: Double,
    mode: TransitMode,
    visitedAt: Long,
): JourneyVisitedStop = JourneyVisitedStop(
    stopId = stopId,
    stopName = name,
    stopPosition = GeoPoint(lat, lon),
    stopKind = TransitLocationKind.STOP,
    modes = setOf(mode),
    visitedAtEpochMillis = visitedAt,
)

private fun journey(
    id: String,
    startedAt: Long,
    finishedAt: Long,
    stops: List<JourneyVisitedStop>,
): Journey = Journey(
    id = id,
    title = "Test journey $id",
    source = JourneySource.LIVE_GPS,
    startedAtEpochMillis = startedAt,
    finishedAtEpochMillis = finishedAt,
    visitedStops = stops,
    path = listOf(
        JourneyPathPoint(GeoPoint(60.1689, 24.9317), startedAt),
        JourneyPathPoint(GeoPoint(60.1712, 24.9414), finishedAt),
    ),
)
