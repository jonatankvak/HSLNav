package com.helstop.core.model

data class DiscoveredLocation(
    val location: TransitLocation,
    val firstDiscoveredAtEpochMillis: Long,
    val firstJourneyId: String,
    val visitCount: Int,
    val exactStopIds: Set<String>,
    val territoryId: String?,
)

enum class AchievementCategory {
    OVERALL,
    TERRITORY,
}

enum class AchievementTier(val xpReward: Int) {
    BRONZE(25),
    SILVER(50),
    GOLD(100),
}

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val category: AchievementCategory,
    val tier: AchievementTier,
    val territoryId: String? = null,
    val currentCount: Int,
    val targetCount: Int,
    val unlockedAtEpochMillis: Long? = null,
) {
    val isUnlocked: Boolean
        get() = unlockedAtEpochMillis != null

    val xpReward: Int
        get() = tier.xpReward
}

data class SuggestedChallenge(
    val id: String,
    val stepOrder: Int,
    val title: String,
    val description: String,
    val xpReward: Int,
    val currentCount: Int,
    val targetCount: Int,
    val isCompleted: Boolean,
    val territoryId: String? = null,
) {
    val progressFraction: Float
        get() = if (targetCount == 0) 1f else (currentCount.toFloat() / targetCount).coerceIn(0f, 1f)
}

data class PlayerLevel(
    val level: Int,
    val totalXp: Int,
    val currentLevelMinXp: Int,
    val nextLevelMinXp: Int,
) {
    val xpIntoCurrentLevel: Int
        get() = (totalXp - currentLevelMinXp).coerceAtLeast(0)

    val xpNeededForNextLevel: Int
        get() = (nextLevelMinXp - currentLevelMinXp).coerceAtLeast(1)

    val progressFraction: Float
        get() = (xpIntoCurrentLevel.toFloat() / xpNeededForNextLevel).coerceIn(0f, 1f)
}

/**
 * @property activeSuggestedChallenge the **Suggested Challenge**, or null once every **Challenge** is complete.
 * @property nextAchievement the **Next Achievement**, or null while there is a **Suggested Challenge** and after every
 * **Achievement** is unlocked.
 */
data class PlayerProgression(
    val journeysCount: Int,
    val discoveries: Map<String, DiscoveredLocation>,
    val territoryProgress: List<TerritoryProgress>,
    val modeProgress: List<ModeStopCatalogProgress>,
    val achievements: List<Achievement>,
    val completedChallenges: List<SuggestedChallenge>,
    val activeSuggestedChallenge: SuggestedChallenge?,
    val nextAchievement: Achievement?,
    val level: PlayerLevel,
    val totalXp: Int,
    val trackedNetworkDiscoveredCount: Int = 0,
    val trackedNetworkTotalCount: Int = 0,
) {
    val discoveredLocationCount: Int
        get() = discoveries.size

    val unlockedAchievementsCount: Int
        get() = achievements.count(Achievement::isUnlocked)
}

/** An accepted [journey] and the [rewards] it added to the **Journeys** before it. */
data class JourneyHistoryEntry(
    val journey: Journey,
    val rewards: JourneyRewards,
) {
    val xpEarned: Int
        get() = rewards.totalXp
}

/**
 * Everything one **Journey** earned **XP** for.
 *
 * @property newLocationIds the **Transit Locations** that it discovered.
 * @property repeatJourneyXp given instead of [discoveryXp] when it discovered nothing.
 * @property territories the **Territories** it explored or claimed. Their **Achievements** are only here.
 * @property achievements the other **Achievements** it unlocked.
 * @property challenges the **Suggested Challenges** it completed.
 */
data class JourneyRewards(
    val newLocationIds: Set<String>,
    val discoveryXp: Int,
    val repeatJourneyXp: Int,
    val territories: List<TerritoryReward>,
    val achievements: List<Achievement>,
    val challenges: List<SuggestedChallenge>,
) {
    val totalXp: Int
        get() = discoveryXp + repeatJourneyXp + territories.sumOf(TerritoryReward::xp) +
            achievements.sumOf(Achievement::xpReward) + challenges.sumOf(SuggestedChallenge::xpReward)
}

/**
 * @property isClaimed true for a **Territory Claim**, false for only its **Milestone**.
 * @property xp for both when one **Journey** reached both.
 */
data class TerritoryReward(
    val territoryId: String,
    val territoryName: String,
    val isClaimed: Boolean,
    val xp: Int,
)

/** An accepted [journey] and the [rewards] it added to the **Journeys** before it. */
data class JourneyReveal(
    val journey: Journey,
    val rewards: JourneyRewardSummary,
)

data class TerritoryProgressDelta(
    val territory: Territory,
    val previousDiscoveredCount: Int,
    val newDiscoveredCount: Int,
    val newlyReachedMilestone: Boolean,
    val newlyClaimed: Boolean,
)

data class JourneyRewardSummary(
    val journeyId: String,
    val newlyDiscoveredLocations: List<TransitLocation>,
    val repeatVisitLocations: List<TransitLocation>,
    val updatedTerritories: List<TerritoryProgressDelta>,
    val newlyUnlockedAchievements: List<Achievement>,
    val completedChallenges: List<SuggestedChallenge>,
    val nextSuggestedChallenge: SuggestedChallenge?,
    val discoveryXp: Int,
    val repeatJourneyXp: Int,
    val achievementXp: Int,
    val challengeXp: Int,
    val totalXpEarned: Int,
    val previousLevel: PlayerLevel,
    val newLevel: PlayerLevel,
) {
    val leveledUp: Boolean
        get() = newLevel.level > previousLevel.level
}
