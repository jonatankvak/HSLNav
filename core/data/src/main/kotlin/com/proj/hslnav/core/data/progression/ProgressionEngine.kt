package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.data.territory.TerritoryMatcher
import com.proj.hslnav.core.model.Achievement
import com.proj.hslnav.core.model.AchievementCategory
import com.proj.hslnav.core.model.AchievementTier
import com.proj.hslnav.core.model.CatalogMode
import com.proj.hslnav.core.model.DiscoveredLocation
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.ModeCatalog
import com.proj.hslnav.core.model.ModeCatalogProgress
import com.proj.hslnav.core.model.PlayerLevel
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.SuggestedChallenge
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryProgress
import com.proj.hslnav.core.model.TerritoryProgressDelta
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitMode

object ProgressionEngine {
    const val DISCOVERY_XP: Int = 10
    const val REPEAT_JOURNEY_XP: Int = 5

    private const val LEVEL_BASE_STEP_XP: Int = 50
    private const val LEVEL_STEP_INCREMENT_XP: Int = 25

    fun derive(
        journeys: List<Journey>,
        territories: List<Territory>,
        modeCatalogs: List<ModeCatalog>,
    ): PlayerProgression {
        val orderedJourneys = journeys.sortedWith(
            compareBy(Journey::startedAtEpochMillis, Journey::finishedAtEpochMillis, Journey::id),
        )

        val discoveriesById = linkedMapOf<String, MutableDiscovery>()
        val unlockedAtByAchievementId = linkedMapOf<String, Long>()
        var discoveryXp = 0
        var repeatJourneyXp = 0
        var journeysProcessed = 0

        orderedJourneys.forEach { journey ->
            val rolledStops = journey.visitedStops.rollUpToCanonicalLocations()
            var newDiscoveriesInJourney = 0

            rolledStops.forEach { rolled ->
                val existing = discoveriesById[rolled.location.id]
                if (existing == null) {
                    newDiscoveriesInJourney++
                    val territoryId = TerritoryMatcher.findTerritoryId(
                        position = rolled.location.position,
                        territories = territories,
                    )
                    discoveriesById[rolled.location.id] = MutableDiscovery(
                        location = rolled.location,
                        firstDiscoveredAtEpochMillis = rolled.earliestVisitedAtEpochMillis,
                        firstJourneyId = journey.id,
                        visitCount = 1,
                        exactStopIds = rolled.exactStopIds.toMutableSet(),
                        territoryId = territoryId,
                    )
                } else {
                    existing.visitCount += 1
                    existing.exactStopIds += rolled.exactStopIds
                    existing.location = existing.location.copy(
                        modes = existing.location.modes + rolled.location.modes,
                    )
                }
            }

            if (newDiscoveriesInJourney > 0) {
                discoveryXp += newDiscoveriesInJourney * DISCOVERY_XP
            } else {
                repeatJourneyXp += REPEAT_JOURNEY_XP
            }

            journeysProcessed += 1
            recordNewlyUnlockedAchievements(
                unlockedAtByAchievementId = unlockedAtByAchievementId,
                journeysCount = journeysProcessed,
                discoveriesById = discoveriesById,
                territories = territories,
                unlockedAtEpochMillis = journey.finishedAtEpochMillis,
            )
        }

        val finalDiscoveries = discoveriesById.mapValues { (_, mutable) -> mutable.toImmutable() }
        val territoryProgress = buildTerritoryProgress(territories, finalDiscoveries)
        val modeProgress = buildModeProgress(modeCatalogs, finalDiscoveries)
        val achievements = buildAchievements(
            journeysCount = journeysProcessed,
            discoveries = finalDiscoveries,
            territoryProgress = territoryProgress,
            unlockedAtByAchievementId = unlockedAtByAchievementId,
        )
        val challenges = buildSuggestedChallengeLadder(
            journeysCount = journeysProcessed,
            discoveriesCount = finalDiscoveries.size,
            territoryProgress = territoryProgress,
        )
        val completedChallenges = challenges.filter(SuggestedChallenge::isCompleted)
        val activeChallenge = challenges.firstOrNull { !it.isCompleted }

        val achievementXp = achievements
            .filter(Achievement::isUnlocked)
            .sumOf(Achievement::xpReward)
        val challengeXp = completedChallenges.sumOf(SuggestedChallenge::xpReward)
        val totalXp = discoveryXp + repeatJourneyXp + achievementXp + challengeXp
        val level = levelForXp(totalXp)

        return PlayerProgression(
            journeysCount = journeysProcessed,
            discoveries = finalDiscoveries,
            territoryProgress = territoryProgress,
            modeProgress = modeProgress,
            achievements = achievements,
            completedChallenges = completedChallenges,
            activeSuggestedChallenge = activeChallenge,
            level = level,
            totalXp = totalXp,
        )
    }

    fun summarizeJourneyRewards(
        priorJourneys: List<Journey>,
        acceptedJourney: Journey,
        territories: List<Territory>,
        modeCatalogs: List<ModeCatalog>,
    ): JourneyRewardSummary {
        val before = derive(priorJourneys, territories, modeCatalogs)
        val after = derive(priorJourneys + acceptedJourney, territories, modeCatalogs)

        val rolledStops = acceptedJourney.visitedStops.rollUpToCanonicalLocations()
        val newlyDiscovered = mutableListOf<TransitLocation>()
        val repeatVisits = mutableListOf<TransitLocation>()
        rolledStops.forEach { rolled ->
            if (rolled.location.id !in before.discoveries) {
                newlyDiscovered += rolled.location
            } else {
                repeatVisits += rolled.location
            }
        }

        val beforeTerritories = before.territoryProgress.associateBy { it.territory.id }
        val updatedTerritories = after.territoryProgress.mapNotNull { afterProgress ->
            val previous = beforeTerritories[afterProgress.territory.id]
            val previousCount = previous?.discoveredCount ?: 0
            if (afterProgress.discoveredCount > previousCount) {
                TerritoryProgressDelta(
                    territory = afterProgress.territory,
                    previousDiscoveredCount = previousCount,
                    newDiscoveredCount = afterProgress.discoveredCount,
                    newlyReachedMilestone = afterProgress.isMilestoneReached && (previous?.isMilestoneReached != true),
                    newlyClaimed = afterProgress.isClaimed && (previous?.isClaimed != true),
                )
            } else {
                null
            }
        }

        val previouslyUnlockedIds = before.achievements
            .filter(Achievement::isUnlocked)
            .mapTo(hashSetOf(), Achievement::id)
        val newlyUnlockedAchievements = after.achievements.filter { achievement ->
            achievement.isUnlocked && achievement.id !in previouslyUnlockedIds
        }

        val previouslyCompletedChallengeIds = before.completedChallenges
            .mapTo(hashSetOf(), SuggestedChallenge::id)
        val newlyCompletedChallenges = after.completedChallenges.filter { challenge ->
            challenge.id !in previouslyCompletedChallengeIds
        }

        val discoveryXp = newlyDiscovered.size * DISCOVERY_XP
        val repeatJourneyXp = if (newlyDiscovered.isEmpty()) REPEAT_JOURNEY_XP else 0
        val achievementXp = newlyUnlockedAchievements.sumOf(Achievement::xpReward)
        val challengeXp = newlyCompletedChallenges.sumOf(SuggestedChallenge::xpReward)

        return JourneyRewardSummary(
            journeyId = acceptedJourney.id,
            newlyDiscoveredLocations = newlyDiscovered,
            repeatVisitLocations = repeatVisits,
            updatedTerritories = updatedTerritories,
            newlyUnlockedAchievements = newlyUnlockedAchievements,
            completedChallenges = newlyCompletedChallenges,
            nextSuggestedChallenge = after.activeSuggestedChallenge,
            discoveryXp = discoveryXp,
            repeatJourneyXp = repeatJourneyXp,
            achievementXp = achievementXp,
            challengeXp = challengeXp,
            totalXpEarned = (after.totalXp - before.totalXp).coerceAtLeast(0),
            previousLevel = before.level,
            newLevel = after.level,
        )
    }

    fun levelForXp(totalXp: Int): PlayerLevel {
        val safeXp = totalXp.coerceAtLeast(0)
        var level = 1
        var currentMin = 0
        while (true) {
            val step = LEVEL_BASE_STEP_XP + (level - 1) * LEVEL_STEP_INCREMENT_XP
            val nextMin = currentMin + step
            if (safeXp < nextMin) {
                return PlayerLevel(
                    level = level,
                    totalXp = safeXp,
                    currentLevelMinXp = currentMin,
                    nextLevelMinXp = nextMin,
                )
            }
            currentMin = nextMin
            level += 1
        }
    }

    private fun recordNewlyUnlockedAchievements(
        unlockedAtByAchievementId: MutableMap<String, Long>,
        journeysCount: Int,
        discoveriesById: Map<String, MutableDiscovery>,
        territories: List<Territory>,
        unlockedAtEpochMillis: Long,
    ) {
        val discoveredCount = discoveriesById.size
        val countsByTerritory = discoveriesById.values
            .mapNotNull(MutableDiscovery::territoryId)
            .groupingBy { it }
            .eachCount()
        val territoriesVisited = countsByTerritory.size

        if (journeysCount >= 1) {
            unlockedAtByAchievementId.putIfAbsent(ACHIEVEMENT_FIRST_RIDE, unlockedAtEpochMillis)
        }
        if (discoveredCount >= 10) {
            unlockedAtByAchievementId.putIfAbsent(ACHIEVEMENT_GETTING_AROUND, unlockedAtEpochMillis)
        }
        if (discoveredCount >= 25) {
            unlockedAtByAchievementId.putIfAbsent(ACHIEVEMENT_NETWORK_EXPLORER, unlockedAtEpochMillis)
        }
        if (territoriesVisited >= 3) {
            unlockedAtByAchievementId.putIfAbsent(ACHIEVEMENT_ACROSS_HELSINKI, unlockedAtEpochMillis)
        }

        territories.forEach { territory ->
            val count = countsByTerritory[territory.id] ?: 0
            if (count >= territory.targetDiscoveryCount) {
                unlockedAtByAchievementId.putIfAbsent(
                    territoryExploreAchievementId(territory.id),
                    unlockedAtEpochMillis,
                )
            }
            if (count >= territory.claimDiscoveryCount) {
                unlockedAtByAchievementId.putIfAbsent(
                    territoryClaimAchievementId(territory.id),
                    unlockedAtEpochMillis,
                )
            }
        }
    }

    private fun buildTerritoryProgress(
        territories: List<Territory>,
        discoveries: Map<String, DiscoveredLocation>,
    ): List<TerritoryProgress> {
        val discoveredByTerritory = discoveries.values
            .filter { it.territoryId != null }
            .groupBy { it.territoryId!! }
        return territories.map { territory ->
            val ids = discoveredByTerritory[territory.id]
                .orEmpty()
                .mapTo(linkedSetOf()) { it.location.id }
            TerritoryProgress(
                territory = territory,
                discoveredLocationIds = ids,
                discoveredCount = ids.size,
                targetCount = territory.targetDiscoveryCount,
                claimCount = territory.claimDiscoveryCount,
            )
        }
    }

    private fun buildModeProgress(
        modeCatalogs: List<ModeCatalog>,
        discoveries: Map<String, DiscoveredLocation>,
    ): List<ModeCatalogProgress> {
        val catalogsByMode = modeCatalogs.associateBy(ModeCatalog::mode)
        return CatalogMode.entries.mapNotNull { mode ->
            val catalog = catalogsByMode[mode] ?: return@mapNotNull null
            val canonicalCatalogIds = catalog.locations.mapTo(hashSetOf(), TransitLocation::id)
            val discoveredCount = canonicalCatalogIds.count { id -> id in discoveries }
            ModeCatalogProgress(
                mode = mode,
                discoveredCount = discoveredCount,
                totalCount = canonicalCatalogIds.size,
            )
        }
    }

    private fun buildAchievements(
        journeysCount: Int,
        discoveries: Map<String, DiscoveredLocation>,
        territoryProgress: List<TerritoryProgress>,
        unlockedAtByAchievementId: Map<String, Long>,
    ): List<Achievement> {
        val discoveredCount = discoveries.size
        val territoriesVisited = territoryProgress.count { it.discoveredCount > 0 }
        val results = mutableListOf(
            Achievement(
                id = ACHIEVEMENT_FIRST_RIDE,
                title = "First Ride",
                description = "Complete your first transit journey in Helsinki.",
                category = AchievementCategory.OVERALL,
                tier = AchievementTier.BRONZE,
                currentCount = journeysCount.coerceAtMost(1),
                targetCount = 1,
                unlockedAtEpochMillis = unlockedAtByAchievementId[ACHIEVEMENT_FIRST_RIDE],
            ),
            Achievement(
                id = ACHIEVEMENT_GETTING_AROUND,
                title = "Getting Around",
                description = "Discover 10 transit locations across the network.",
                category = AchievementCategory.OVERALL,
                tier = AchievementTier.SILVER,
                currentCount = discoveredCount.coerceAtMost(10),
                targetCount = 10,
                unlockedAtEpochMillis = unlockedAtByAchievementId[ACHIEVEMENT_GETTING_AROUND],
            ),
            Achievement(
                id = ACHIEVEMENT_ACROSS_HELSINKI,
                title = "Across Helsinki",
                description = "Discover transit locations in 3 different territories.",
                category = AchievementCategory.OVERALL,
                tier = AchievementTier.SILVER,
                currentCount = territoriesVisited.coerceAtMost(3),
                targetCount = 3,
                unlockedAtEpochMillis = unlockedAtByAchievementId[ACHIEVEMENT_ACROSS_HELSINKI],
            ),
            Achievement(
                id = ACHIEVEMENT_NETWORK_EXPLORER,
                title = "Network Explorer",
                description = "Discover 25 unique transit locations.",
                category = AchievementCategory.OVERALL,
                tier = AchievementTier.GOLD,
                currentCount = discoveredCount.coerceAtMost(25),
                targetCount = 25,
                unlockedAtEpochMillis = unlockedAtByAchievementId[ACHIEVEMENT_NETWORK_EXPLORER],
            ),
        )

        territoryProgress.forEach { progress ->
            val territory = progress.territory
            val exploreId = territoryExploreAchievementId(territory.id)
            val claimId = territoryClaimAchievementId(territory.id)
            results += Achievement(
                id = exploreId,
                title = "Explore ${territory.name}",
                description = "Discover ${territory.targetDiscoveryCount} transit locations in ${territory.name}.",
                category = AchievementCategory.TERRITORY,
                tier = AchievementTier.BRONZE,
                territoryId = territory.id,
                currentCount = progress.discoveredCount.coerceAtMost(territory.targetDiscoveryCount),
                targetCount = territory.targetDiscoveryCount,
                unlockedAtEpochMillis = unlockedAtByAchievementId[exploreId],
            )
            results += Achievement(
                id = claimId,
                title = "Claim ${territory.name}",
                description = "Discover ${territory.claimDiscoveryCount} transit locations in ${territory.name}.",
                category = AchievementCategory.TERRITORY,
                tier = AchievementTier.GOLD,
                territoryId = territory.id,
                currentCount = progress.discoveredCount.coerceAtMost(territory.claimDiscoveryCount),
                targetCount = territory.claimDiscoveryCount,
                unlockedAtEpochMillis = unlockedAtByAchievementId[claimId],
            )
        }

        return results
    }

    private fun buildSuggestedChallengeLadder(
        journeysCount: Int,
        discoveriesCount: Int,
        territoryProgress: List<TerritoryProgress>,
    ): List<SuggestedChallenge> {
        val territoriesWithDiscoveries = territoryProgress.count { it.discoveredCount > 0 }
        val territoriesWithMilestone = territoryProgress.count(TerritoryProgress::isMilestoneReached)
        val claimedTerritories = territoryProgress.count(TerritoryProgress::isClaimed)

        return listOf(
            SuggestedChallenge(
                id = CHALLENGE_FIRST_JOURNEY,
                stepOrder = 1,
                title = "Take your first journey",
                description = "Record or simulate a Helsinki transit journey to begin your map.",
                xpReward = 20,
                currentCount = journeysCount.coerceAtMost(1),
                targetCount = 1,
                isCompleted = journeysCount >= 1,
            ),
            SuggestedChallenge(
                id = CHALLENGE_DISCOVER_3,
                stepOrder = 2,
                title = "Discover 3 transit locations",
                description = "Visit 3 unique stops or stations across the Helsinki network.",
                xpReward = 25,
                currentCount = discoveriesCount.coerceAtMost(3),
                targetCount = 3,
                isCompleted = discoveriesCount >= 3,
            ),
            SuggestedChallenge(
                id = CHALLENGE_FIRST_TERRITORY_MILESTONE,
                stepOrder = 3,
                title = "Reach a territory milestone",
                description = "Hit the exploration goal in any Helsinki territory.",
                xpReward = 35,
                currentCount = territoriesWithMilestone.coerceAtMost(1),
                targetCount = 1,
                isCompleted = territoriesWithMilestone >= 1,
            ),
            SuggestedChallenge(
                id = CHALLENGE_TWO_TERRITORIES,
                stepOrder = 4,
                title = "Explore a second territory",
                description = "Discover transit locations in 2 different territories.",
                xpReward = 35,
                currentCount = territoriesWithDiscoveries.coerceAtMost(2),
                targetCount = 2,
                isCompleted = territoriesWithDiscoveries >= 2,
            ),
            SuggestedChallenge(
                id = CHALLENGE_DISCOVER_8,
                stepOrder = 5,
                title = "Discover 8 transit locations",
                description = "Expand your personal map to 8 unique stops or stations.",
                xpReward = 40,
                currentCount = discoveriesCount.coerceAtMost(8),
                targetCount = 8,
                isCompleted = discoveriesCount >= 8,
            ),
            SuggestedChallenge(
                id = CHALLENGE_FOUR_TERRITORIES,
                stepOrder = 6,
                title = "Venture across 4 territories",
                description = "Discover transit locations in 4 distinct Helsinki-region territories.",
                xpReward = 50,
                currentCount = territoriesWithDiscoveries.coerceAtMost(4),
                targetCount = 4,
                isCompleted = territoriesWithDiscoveries >= 4,
            ),
            SuggestedChallenge(
                id = CHALLENGE_CLAIM_TERRITORY,
                stepOrder = 7,
                title = "Claim a Helsinki territory",
                description = "Reach the full claim target in any territory.",
                xpReward = 75,
                currentCount = claimedTerritories.coerceAtMost(1),
                targetCount = 1,
                isCompleted = claimedTerritories >= 1,
            ),
        )
    }

    private fun List<JourneyVisitedStop>.rollUpToCanonicalLocations(): List<RolledJourneyLocation> {
        val grouped = linkedMapOf<String, MutableRolledStop>()
        forEach { stop ->
            val canonical = stop.toCanonicalLocation()
            val existing = grouped[canonical.id]
            if (existing == null) {
                grouped[canonical.id] = MutableRolledStop(
                    location = canonical,
                    modes = canonical.modes.toMutableSet(),
                    exactStopIds = linkedSetOf(stop.stopId),
                    earliestVisitedAtEpochMillis = stop.visitedAtEpochMillis,
                )
            } else {
                existing.modes += canonical.modes
                existing.exactStopIds += stop.stopId
                if (stop.visitedAtEpochMillis < existing.earliestVisitedAtEpochMillis) {
                    existing.earliestVisitedAtEpochMillis = stop.visitedAtEpochMillis
                }
            }
        }
        return grouped.values.map { rolled ->
            RolledJourneyLocation(
                location = rolled.location.copy(modes = rolled.modes.toSet()),
                exactStopIds = rolled.exactStopIds.toSet(),
                earliestVisitedAtEpochMillis = rolled.earliestVisitedAtEpochMillis,
            )
        }
    }

    private data class MutableRolledStop(
        val location: TransitLocation,
        val modes: MutableSet<TransitMode>,
        val exactStopIds: MutableSet<String>,
        var earliestVisitedAtEpochMillis: Long,
    )

    private data class RolledJourneyLocation(
        val location: TransitLocation,
        val exactStopIds: Set<String>,
        val earliestVisitedAtEpochMillis: Long,
    )

    private data class MutableDiscovery(
        var location: TransitLocation,
        val firstDiscoveredAtEpochMillis: Long,
        val firstJourneyId: String,
        var visitCount: Int,
        val exactStopIds: MutableSet<String>,
        val territoryId: String?,
    ) {
        fun toImmutable(): DiscoveredLocation = DiscoveredLocation(
            location = location,
            firstDiscoveredAtEpochMillis = firstDiscoveredAtEpochMillis,
            firstJourneyId = firstJourneyId,
            visitCount = visitCount,
            exactStopIds = exactStopIds.toSet(),
            territoryId = territoryId,
        )
    }

    const val ACHIEVEMENT_FIRST_RIDE = "first-ride"
    const val ACHIEVEMENT_GETTING_AROUND = "getting-around"
    const val ACHIEVEMENT_ACROSS_HELSINKI = "across-helsinki"
    const val ACHIEVEMENT_NETWORK_EXPLORER = "network-explorer"

    const val CHALLENGE_FIRST_JOURNEY = "challenge-first-journey"
    const val CHALLENGE_DISCOVER_3 = "challenge-discover-3"
    const val CHALLENGE_FIRST_TERRITORY_MILESTONE = "challenge-first-territory-milestone"
    const val CHALLENGE_TWO_TERRITORIES = "challenge-two-territories"
    const val CHALLENGE_DISCOVER_8 = "challenge-discover-8"
    const val CHALLENGE_FOUR_TERRITORIES = "challenge-four-territories"
    const val CHALLENGE_CLAIM_TERRITORY = "challenge-claim-territory"

    fun territoryExploreAchievementId(territoryId: String): String =
        "territory-explore-$territoryId"

    fun territoryClaimAchievementId(territoryId: String): String =
        "territory-claim-$territoryId"
}
