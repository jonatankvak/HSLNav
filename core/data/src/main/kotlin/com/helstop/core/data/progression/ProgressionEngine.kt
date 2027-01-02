package com.helstop.core.data.progression

import com.helstop.core.data.territory.TerritoryMatcher
import com.helstop.core.model.Achievement
import com.helstop.core.model.AchievementCategory
import com.helstop.core.model.AchievementTier
import com.helstop.core.model.DiscoveredLocation
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.model.JourneyReveal
import com.helstop.core.model.JourneyRewardSummary
import com.helstop.core.model.JourneyRewards
import com.helstop.core.model.JourneyVisitedStop
import com.helstop.core.model.ModeStopCatalog
import com.helstop.core.model.ModeStopCatalogProgress
import com.helstop.core.model.PlayerLevel
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.SuggestedChallenge
import com.helstop.core.model.Territory
import com.helstop.core.model.TerritoryProgress
import com.helstop.core.model.TerritoryProgressDelta
import com.helstop.core.model.TerritoryReward
import com.helstop.core.model.TrackedMode
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.groupByStation

object ProgressionEngine {
    const val DISCOVERY_XP: Int = 10
    const val REPEAT_JOURNEY_XP: Int = 5

    private const val LEVEL_BASE_STEP_XP: Int = 50
    private const val LEVEL_STEP_INCREMENT_XP: Int = 25

    internal val JourneyOrder: Comparator<Journey> = Journey.ChronologicalOrder

    fun derive(
        journeys: List<Journey>,
        territories: List<Territory>,
        modeStopCatalogs: List<ModeStopCatalog>,
    ): PlayerProgression {
        val orderedJourneys = journeys.sortedWith(JourneyOrder)
        val accumulator = ProgressionAccumulator(territories)
        orderedJourneys.forEach { journey ->
            accumulator.process(journey)
        }

        val finalDiscoveries = accumulator.discoveriesById.mapValues { (_, mutable) -> mutable.toImmutable() }
        val territoryProgress = buildTerritoryProgress(territories, finalDiscoveries)
        val modeProgress = buildModeProgress(modeStopCatalogs, finalDiscoveries)
        val trackedNetworkLocationIds = modeStopCatalogs.flatMapTo(hashSetOf()) { catalog ->
            catalog.locations.map(TransitLocation::id)
        }
        val trackedNetworkDiscoveredCount = trackedNetworkLocationIds.count { id -> id in finalDiscoveries }
        val trackedNetworkTotalCount = trackedNetworkLocationIds.size
        val achievements = buildAchievements(
            journeysCount = accumulator.journeysProcessed,
            discoveries = finalDiscoveries,
            territoryProgress = territoryProgress,
            unlockedAtByAchievementId = accumulator.unlockedAtByAchievementId,
        )
        val challenges = buildSuggestedChallengeLadder(
            journeysCount = accumulator.journeysProcessed,
            discoveriesCount = finalDiscoveries.size,
            territoriesWithDiscoveries = territoryProgress.count { it.discoveredCount > 0 },
            territoriesWithMilestone = territoryProgress.count(TerritoryProgress::isMilestoneReached),
            claimedTerritories = territoryProgress.count(TerritoryProgress::isClaimed),
        )
        val completedChallenges = challenges.filter(SuggestedChallenge::isCompleted)
        val activeChallenge = challenges.firstOrNull { !it.isCompleted }

        val achievementXp = achievements
            .filter(Achievement::isUnlocked)
            .sumOf(Achievement::xpReward)
        val challengeXp = completedChallenges.sumOf(SuggestedChallenge::xpReward)
        val totalXp = accumulator.discoveryXp + accumulator.repeatJourneyXp + achievementXp + challengeXp
        val level = levelForXp(totalXp)

        return PlayerProgression(
            journeysCount = accumulator.journeysProcessed,
            discoveries = finalDiscoveries,
            territoryProgress = territoryProgress,
            modeProgress = modeProgress,
            achievements = achievements,
            completedChallenges = completedChallenges,
            activeSuggestedChallenge = activeChallenge,
            nextAchievement = if (activeChallenge == null) achievements.closestToUnlock() else null,
            level = level,
            totalXp = totalXp,
            trackedNetworkDiscoveredCount = trackedNetworkDiscoveredCount,
            trackedNetworkTotalCount = trackedNetworkTotalCount,
        )
    }

    /** Every **Journey**, newest first, with what it earned on top of the **Journeys** before it. */
    fun deriveHistory(
        journeys: List<Journey>,
        territories: List<Territory>,
    ): List<JourneyHistoryEntry> {
        if (journeys.isEmpty()) return emptyList()
        val accumulator = ProgressionAccumulator(territories)
        val outcomes = journeys.sortedWith(JourneyOrder).map { journey -> journey to accumulator.process(journey) }

        // Only the final counts are known here, but an unlocked Achievement always shows its target.
        val discoveries = accumulator.discoveriesById.mapValues { (_, mutable) -> mutable.toImmutable() }
        val unlockedAchievements = buildAchievements(
            journeysCount = accumulator.journeysProcessed,
            discoveries = discoveries,
            territoryProgress = buildTerritoryProgress(territories, discoveries),
            unlockedAtByAchievementId = accumulator.unlockedAtByAchievementId,
        ).filter(Achievement::isUnlocked)
        val territoryNames = territories.associate { it.id to it.name }

        return outcomes.map { (journey, outcome) ->
            JourneyHistoryEntry(journey, outcome.toRewards(unlockedAchievements, territoryNames))
        }.asReversed()
    }

    /** What the **Journey** added to the ones before it in [JourneyOrder], or null when [journeys] lacks it. */
    fun deriveReveal(
        journeyId: String,
        journeys: List<Journey>,
        territories: List<Territory>,
        modeStopCatalogs: List<ModeStopCatalog>,
    ): JourneyReveal? {
        val journey = journeys.find { it.id == journeyId } ?: return null
        val rewards = summarizeJourneyRewards(
            priorJourneys = journeys.filter { JourneyOrder.compare(it, journey) < 0 },
            acceptedJourney = journey,
            territories = territories,
            modeStopCatalogs = modeStopCatalogs,
        )
        return JourneyReveal(journey, rewards)
    }

    fun summarizeJourneyRewards(
        priorJourneys: List<Journey>,
        acceptedJourney: Journey,
        territories: List<Territory>,
        modeStopCatalogs: List<ModeStopCatalog>,
    ): JourneyRewardSummary {
        val before = derive(priorJourneys, territories, modeStopCatalogs)
        val after = derive(priorJourneys + acceptedJourney, territories, modeStopCatalogs)

        val groupedStops = acceptedJourney.visitedStops.groupVisitedStopsByStation()
        val newlyDiscovered = mutableListOf<TransitLocation>()
        val repeatVisits = mutableListOf<TransitLocation>()
        groupedStops.forEach { grouped ->
            if (grouped.location.id !in before.discoveries) {
                newlyDiscovered += grouped.location
            } else {
                repeatVisits += grouped.location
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
        modeStopCatalogs: List<ModeStopCatalog>,
        discoveries: Map<String, DiscoveredLocation>,
    ): List<ModeStopCatalogProgress> {
        val catalogsByMode = modeStopCatalogs.associateBy(ModeStopCatalog::mode)
        return TrackedMode.entries.mapNotNull { mode ->
            val catalog = catalogsByMode[mode] ?: return@mapNotNull null
            val locationIds = catalog.locations.mapTo(hashSetOf(), TransitLocation::id)
            val discoveredCount = locationIds.count { id -> id in discoveries }
            ModeStopCatalogProgress(
                mode = mode,
                discoveredCount = discoveredCount,
                totalCount = locationIds.size,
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
                description = "Finish your first journey.",
                category = AchievementCategory.OVERALL,
                tier = AchievementTier.BRONZE,
                currentCount = journeysCount.coerceAtMost(1),
                targetCount = 1,
                unlockedAtEpochMillis = unlockedAtByAchievementId[ACHIEVEMENT_FIRST_RIDE],
            ),
            Achievement(
                id = ACHIEVEMENT_GETTING_AROUND,
                title = "Getting Around",
                description = "Find 10 stops.",
                category = AchievementCategory.OVERALL,
                tier = AchievementTier.SILVER,
                currentCount = discoveredCount.coerceAtMost(10),
                targetCount = 10,
                unlockedAtEpochMillis = unlockedAtByAchievementId[ACHIEVEMENT_GETTING_AROUND],
            ),
            Achievement(
                id = ACHIEVEMENT_ACROSS_HELSINKI,
                title = "Across Helsinki",
                description = "Find stops in 3 Territories.",
                category = AchievementCategory.OVERALL,
                tier = AchievementTier.SILVER,
                currentCount = territoriesVisited.coerceAtMost(3),
                targetCount = 3,
                unlockedAtEpochMillis = unlockedAtByAchievementId[ACHIEVEMENT_ACROSS_HELSINKI],
            ),
            Achievement(
                id = ACHIEVEMENT_NETWORK_EXPLORER,
                title = "Network Explorer",
                description = "Find 25 stops.",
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
        territoriesWithDiscoveries: Int,
        territoriesWithMilestone: Int,
        claimedTerritories: Int,
    ): List<SuggestedChallenge> = listOf(
        SuggestedChallenge(
            id = CHALLENGE_FIRST_JOURNEY,
            stepOrder = 1,
            title = "Take your first journey",
            description = "Ride any HSL vehicle to begin your map.",
            xpReward = 20,
            currentCount = journeysCount.coerceAtMost(1),
            targetCount = 1,
            isCompleted = journeysCount >= 1,
        ),
        SuggestedChallenge(
            id = CHALLENGE_DISCOVER_3,
            stepOrder = 2,
            title = "Discover 3 stops",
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
            description = "Reach the Milestone in any Helsinki territory.",
            xpReward = 35,
            currentCount = territoriesWithMilestone.coerceAtMost(1),
            targetCount = 1,
            isCompleted = territoriesWithMilestone >= 1,
        ),
        SuggestedChallenge(
            id = CHALLENGE_TWO_TERRITORIES,
            stepOrder = 4,
            title = "Reach a second territory",
            description = "Discover transit locations in 2 different territories.",
            xpReward = 35,
            currentCount = territoriesWithDiscoveries.coerceAtMost(2),
            targetCount = 2,
            isCompleted = territoriesWithDiscoveries >= 2,
        ),
        SuggestedChallenge(
            id = CHALLENGE_DISCOVER_8,
            stepOrder = 5,
            title = "Discover 8 stops",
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

    private class ProgressionAccumulator(
        private val territories: List<Territory>,
    ) {
        private val territoriesById = territories.associateBy(Territory::id)
        private val countsByTerritory = hashMapOf<String, Int>()
        val discoveriesById = linkedMapOf<String, MutableDiscovery>()
        val unlockedAtByAchievementId = linkedMapOf<String, Long>()

        var journeysProcessed: Int = 0
            private set
        var discoveryXp: Int = 0
            private set
        var repeatJourneyXp: Int = 0
            private set
        private val completedChallengeIds = hashSetOf<String>()
        private var territoriesWithMilestone: Int = 0
        private var claimedTerritories: Int = 0

        fun process(journey: Journey): JourneyOutcome {
            val groupedStops = journey.visitedStops.groupVisitedStopsByStation()
            val newLocationIds = linkedSetOf<String>()
            val previouslyUnlockedIds = unlockedAtByAchievementId.keys.toSet()

            groupedStops.forEach { grouped ->
                val existing = discoveriesById[grouped.location.id]
                if (existing == null) {
                    newLocationIds += grouped.location.id
                    recordNewDiscovery(grouped, journey)
                } else {
                    existing.visitCount += 1
                    existing.exactStopIds += grouped.exactStopIds
                    existing.location = existing.location.copy(
                        modes = existing.location.modes + grouped.location.modes,
                    )
                }
            }

            val earnedDiscoveryXp = newLocationIds.size * DISCOVERY_XP
            val earnedRepeatXp = if (newLocationIds.isEmpty()) REPEAT_JOURNEY_XP else 0
            discoveryXp += earnedDiscoveryXp
            repeatJourneyXp += earnedRepeatXp

            journeysProcessed += 1
            unlockOverallAchievements(journey.finishedAtEpochMillis)
            return JourneyOutcome(
                newLocationIds = newLocationIds,
                discoveryXp = earnedDiscoveryXp,
                repeatJourneyXp = earnedRepeatXp,
                unlockedAchievementIds = unlockedAtByAchievementId.keys - previouslyUnlockedIds,
                completedChallenges = takeNewlyCompletedChallenges(),
            )
        }

        private fun takeNewlyCompletedChallenges(): List<SuggestedChallenge> = buildSuggestedChallengeLadder(
            journeysCount = journeysProcessed,
            discoveriesCount = discoveriesById.size,
            territoriesWithDiscoveries = countsByTerritory.size,
            territoriesWithMilestone = territoriesWithMilestone,
            claimedTerritories = claimedTerritories,
        ).filter { it.isCompleted && completedChallengeIds.add(it.id) }

        private fun recordNewDiscovery(
            grouped: GroupedJourneyLocation,
            journey: Journey,
        ) {
            val territoryId = TerritoryMatcher.findTerritoryId(
                position = grouped.location.position,
                territories = territories,
            )
            discoveriesById[grouped.location.id] = MutableDiscovery(
                location = grouped.location,
                firstDiscoveredAtEpochMillis = grouped.earliestVisitedAtEpochMillis,
                firstJourneyId = journey.id,
                visitCount = 1,
                exactStopIds = grouped.exactStopIds.toMutableSet(),
                territoryId = territoryId,
            )
            if (territoryId == null) return

            val previousCount = countsByTerritory[territoryId] ?: 0
            val newCount = previousCount + 1
            countsByTerritory[territoryId] = newCount
            val territory = territoriesById[territoryId] ?: return
            if (previousCount < territory.targetDiscoveryCount && newCount >= territory.targetDiscoveryCount) {
                territoriesWithMilestone += 1
                unlock(territoryExploreAchievementId(territory.id), journey.finishedAtEpochMillis)
            }
            if (previousCount < territory.claimDiscoveryCount && newCount >= territory.claimDiscoveryCount) {
                claimedTerritories += 1
                unlock(territoryClaimAchievementId(territory.id), journey.finishedAtEpochMillis)
            }
        }

        private fun unlockOverallAchievements(unlockedAtEpochMillis: Long) {
            if (journeysProcessed >= 1) {
                unlock(ACHIEVEMENT_FIRST_RIDE, unlockedAtEpochMillis)
            }
            if (discoveriesById.size >= 10) {
                unlock(ACHIEVEMENT_GETTING_AROUND, unlockedAtEpochMillis)
            }
            if (countsByTerritory.size >= 3) {
                unlock(ACHIEVEMENT_ACROSS_HELSINKI, unlockedAtEpochMillis)
            }
            if (discoveriesById.size >= 25) {
                unlock(ACHIEVEMENT_NETWORK_EXPLORER, unlockedAtEpochMillis)
            }
        }

        private fun unlock(id: String, unlockedAtEpochMillis: Long) {
            unlockedAtByAchievementId.putIfAbsent(id, unlockedAtEpochMillis)
        }
    }

    /** What processing one **Journey** changed. */
    private class JourneyOutcome(
        val newLocationIds: Set<String>,
        val discoveryXp: Int,
        val repeatJourneyXp: Int,
        val unlockedAchievementIds: Set<String>,
        val completedChallenges: List<SuggestedChallenge>,
    ) {
        fun toRewards(
            unlockedAchievements: List<Achievement>,
            territoryNames: Map<String, String>,
        ): JourneyRewards {
            val (territoryAchievements, otherAchievements) = unlockedAchievements
                .filter { it.id in unlockedAchievementIds }
                .partition { it.territoryId != null }
            return JourneyRewards(
                newLocationIds = newLocationIds,
                discoveryXp = discoveryXp,
                repeatJourneyXp = repeatJourneyXp,
                territories = territoryAchievements.groupBy { it.territoryId.orEmpty() }.map { (id, achievements) ->
                    TerritoryReward(
                        territoryId = id,
                        territoryName = territoryNames.getValue(id),
                        isClaimed = achievements.any { it.id == territoryClaimAchievementId(id) },
                        xp = achievements.sumOf(Achievement::xpReward),
                    )
                },
                achievements = otherAchievements,
                challenges = completedChallenges,
            )
        }
    }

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

/**
 * The locked one that needs the fewest further **Discoveries**. If several need the same number, the highest tier
 * wins, and then the first one in the list.
 */
private fun List<Achievement>.closestToUnlock(): Achievement? = filterNot(Achievement::isUnlocked)
    .minWithOrNull(
        compareBy<Achievement> { it.targetCount - it.currentCount }.thenByDescending(Achievement::tier),
    )

private fun List<JourneyVisitedStop>.groupVisitedStopsByStation(): List<GroupedJourneyLocation> =
    groupByStation(
        locationOf = JourneyVisitedStop::toStopLocation,
        parentStationOf = JourneyVisitedStop::parentStationLocationOrNull,
    ).map { grouped ->
        GroupedJourneyLocation(
            location = grouped.location,
            exactStopIds = grouped.sourceItems.mapTo(linkedSetOf(), JourneyVisitedStop::stopId),
            earliestVisitedAtEpochMillis = grouped.sourceItems.minOf(JourneyVisitedStop::visitedAtEpochMillis),
        )
    }

private data class GroupedJourneyLocation(
    val location: TransitLocation,
    val exactStopIds: Set<String>,
    val earliestVisitedAtEpochMillis: Long,
)
