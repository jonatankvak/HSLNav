package com.helstop.feature.explore

import androidx.compose.runtime.Immutable
import com.helstop.core.data.ongoing.toDroppedRideNotices
import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.designsystem.compactLabel
import com.helstop.core.maps.JourneyMapData
import com.helstop.core.maps.JourneyTrail
import com.helstop.core.maps.TerritoryOverlay
import com.helstop.core.maps.TerritoryOverlayStatus
import com.helstop.core.maps.TransitMapItem
import com.helstop.core.maps.toMapData
import com.helstop.core.model.Achievement
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyReveal
import com.helstop.core.model.JourneyRewardSummary
import com.helstop.core.model.JourneyRide
import com.helstop.core.model.PlayerLevel
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.RejectedRide
import com.helstop.core.model.SuggestedChallenge
import com.helstop.core.model.TerritoryProgressDelta
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitMode
import java.util.Locale
import kotlin.math.roundToInt

/** Visual category of one row in the Reward Panel (`DESIGN.md` §7.3). */
enum class ExploreRewardRowKind {
    TERRITORY_EXPLORED,
    TERRITORY_CLAIMED,
    ACHIEVEMENT,
    CHALLENGE,
    DROPPED_RIDE,
}

/** One row in the Reward Panel below the header. */
@Immutable
data class ExploreRewardRow(
    val id: String,
    val kind: ExploreRewardRowKind,
    val title: String,
    val subtitle: String,
    val xp: Int? = null,
) {
    /** Territory rows appear in Beat 3; all remaining rows stamp in during Beat 5. */
    val isTerritoryRow: Boolean
        get() = kind == ExploreRewardRowKind.TERRITORY_EXPLORED || kind == ExploreRewardRowKind.TERRITORY_CLAIMED
}

/**
 * The **Territory** highlighted in the top HUD during Rewards (`DESIGN.md` §7.3), with its before
 * and after counts so the Territory Pill can animate smoothly during Beat 3.
 */
@Immutable
data class ExploreRewardTerritory(
    val id: String,
    val name: String,
    val previousDiscoveredCount: Int,
    val newDiscoveredCount: Int,
    val milestoneCount: Int,
    val claimCount: Int,
) {
    fun atFraction(fraction: Float): ExploreCurrentTerritory {
        val clamped = fraction.coerceIn(0f, 1f)
        val count = previousDiscoveredCount +
            ((newDiscoveredCount - previousDiscoveredCount) * clamped).roundToInt()
        return ExploreCurrentTerritory(
            name = name,
            discoveredCount = count.coerceAtMost(claimCount),
            milestoneCount = milestoneCount,
            claimCount = claimCount,
        )
    }

    fun barProgress(fraction: Float): Float {
        if (claimCount <= 0) return 0f
        val clamped = fraction.coerceIn(0f, 1f)
        val interpolated = previousDiscoveredCount + (newDiscoveredCount - previousDiscoveredCount) * clamped
        return (interpolated / claimCount).coerceIn(0f, 1f)
    }
}

/** State of the Reward Panel shown on Explore after an **Ongoing Journey** is accepted (`DESIGN.md` §7.3). */
@Immutable
sealed interface ExploreRewardsUiState {
    val journeyId: String

    data class Loading(
        override val journeyId: String,
        val path: JourneyTrail?,
        val passedStops: List<TransitMapItem> = emptyList(),
    ) : ExploreRewardsUiState

    data class Error(
        override val journeyId: String,
        val path: JourneyTrail?,
        val passedStops: List<TransitMapItem> = emptyList(),
    ) : ExploreRewardsUiState

    data class Ready(
        override val journeyId: String,
        val title: String,
        val subtitle: String,
        val baseXp: Int,
        val totalXp: Int,
        val rows: List<ExploreRewardRow>,
        val previousLevel: PlayerLevel,
        val newLevel: PlayerLevel,
        val leveledUp: Boolean,
        val hasCelebration: Boolean,
        val featuredTerritory: ExploreRewardTerritory?,
        val preJourneyTerritories: List<TerritoryOverlay>,
        val highlightedTerritories: List<TerritoryOverlay>,
        val mapData: JourneyMapData,
        val newStopCount: Int,
    ) : ExploreRewardsUiState {
        val knownMapStops: List<TransitMapItem> = mapData.locations.filterNot(TransitMapItem::newlyDiscovered)

        val newMapStops: List<TransitMapItem> = mapData.locations.filter(TransitMapItem::newlyDiscovered)
    }
}

/**
 * Builds the Reward Panel state from a loaded [JourneyReveal], enforcing the exact row ordering,
 * copy, territory highlight selection, and XP accounting rules of `DESIGN.md` §7.3.
 */
internal fun buildExploreRewardsReady(
    reveal: JourneyReveal,
    rejectedRides: List<RejectedRide>,
    progression: PlayerProgression,
    territoryOverlays: List<TerritoryOverlay>,
): ExploreRewardsUiState.Ready {
    val journey = reveal.journey
    val rewards = reveal.rewards
    val newStopCount = rewards.newlyDiscoveredLocations.size
    val totalStopCount = newStopCount + rewards.repeatVisitLocations.size
    val (title, subtitle) = buildHeaderCopy(
        journey = journey,
        newStopCount = newStopCount,
        totalStopCount = totalStopCount,
        leveledUp = rewards.leveledUp,
        newLevel = rewards.newLevel.level,
    )
    val rows = buildRewardRows(
        rewards = rewards,
        rejectedRides = rejectedRides,
        progression = progression,
    )
    val featuredTerritory = selectFeaturedTerritory(
        journey = journey,
        updatedTerritories = rewards.updatedTerritories,
        progression = progression,
    )
    val deltasById = rewards.updatedTerritories.associateBy { it.territory.id }
    val litTerritoryIds = rewards.updatedTerritories
        .filter { it.newlyReachedMilestone || it.newlyClaimed }
        .mapTo(hashSetOf()) { it.territory.id }
    val preJourneyTerritories = territoryOverlays.map { overlay ->
        val delta = deltasById[overlay.id] ?: return@map overlay
        overlay.copy(
            status = when {
                delta.previousDiscoveredCount >= delta.territory.claimDiscoveryCount -> TerritoryOverlayStatus.CLAIMED
                delta.previousDiscoveredCount > 0 -> TerritoryOverlayStatus.IN_PROGRESS
                else -> TerritoryOverlayStatus.UNCLAIMED
            },
        )
    }
    val highlightedTerritories = territoryOverlays.map { overlay ->
        if (overlay.id in litTerritoryIds) overlay.copy(status = TerritoryOverlayStatus.HIGHLIGHTED) else overlay
    }
    val newlyDiscoveredIds = rewards.newlyDiscoveredLocations.mapTo(hashSetOf(), TransitLocation::id)

    return ExploreRewardsUiState.Ready(
        journeyId = journey.id,
        title = title,
        subtitle = subtitle,
        baseXp = rewards.discoveryXp + rewards.repeatJourneyXp,
        totalXp = rewards.totalXpEarned,
        rows = rows,
        previousLevel = rewards.previousLevel,
        newLevel = rewards.newLevel,
        leveledUp = rewards.leveledUp,
        hasCelebration = rewards.leveledUp || rewards.newlyUnlockedAchievements.isNotEmpty(),
        featuredTerritory = featuredTerritory,
        preJourneyTerritories = preJourneyTerritories,
        highlightedTerritories = highlightedTerritories,
        mapData = journey.toMapData(newlyDiscoveredIds),
        newStopCount = newStopCount,
    )
}

private fun buildHeaderCopy(
    journey: Journey,
    newStopCount: Int,
    totalStopCount: Int,
    leveledUp: Boolean,
    newLevel: Int,
): Pair<String, String> {
    val ridesSummary = formatRidesSummary(journey.rides)
    return when {
        leveledUp -> {
            val stopsPart = when (newStopCount) {
                0 -> "No new stops"
                1 -> "1 new stop"
                else -> "$newStopCount new stops"
            }
            "Level $newLevel!" to listOfNotNull(stopsPart, ridesSummary?.lowercaseFirst()).joinToString(" · ")
        }

        newStopCount == 0 -> {
            val subtitle = when (totalStopCount) {
                0 -> "Riding still counts."
                1 -> "You already knew this stop. Riding still counts."
                else -> "You knew all $totalStopCount. Riding still counts."
            }
            "No new stops this time" to subtitle
        }

        else -> {
            val title = if (newStopCount == 1) "1 new stop" else "$newStopCount new stops"
            val totalPart = if (totalStopCount == 1) "1 stop in all" else "$totalStopCount stops in all"
            val subtitle = listOfNotNull(
                ridesSummary,
                totalPart.takeIf { totalStopCount > newStopCount || ridesSummary == null },
            ).joinToString(" · ")
            title to subtitle
        }
    }
}

private fun formatRidesSummary(rides: List<JourneyRide>): String? {
    val labels = rides.mapNotNull { ride ->
        val mode = ride.mode ?: ride.vehicle?.mode ?: return@mapNotNull null
        val modeLabel = if (mode == TransitMode.OTHER) "Vehicle" else mode.compactLabel
        val routeName = ride.vehicle?.routeName?.trim().orEmpty()
        if (routeName.isEmpty()) modeLabel else "$modeLabel $routeName"
    }.distinct()
    if (labels.isEmpty()) return null
    return labels.mapIndexed { index, label -> if (index == 0) label else label.lowercaseFirst() }
        .joinToString(", ")
}

/**
 * Strict order from `DESIGN.md` §7.3: Territories, Achievements, Challenges, then rides that did
 * not count. Territory Achievements are folded into their Territory row so they never appear twice.
 */
private fun buildRewardRows(
    rewards: JourneyRewardSummary,
    rejectedRides: List<RejectedRide>,
    progression: PlayerProgression,
): List<ExploreRewardRow> {
    val (territoryAchievements, overallAchievements) = rewards.newlyUnlockedAchievements
        .partition { it.territoryId != null }
    return buildList {
        addAll(territoryRewardRows(territoryAchievements, rewards.updatedTerritories, progression))
        overallAchievements.sortedByDescending(Achievement::xpReward).forEach { achievement ->
            add(
                ExploreRewardRow(
                    id = "achievement-${achievement.id}",
                    kind = ExploreRewardRowKind.ACHIEVEMENT,
                    title = achievement.title,
                    subtitle = "Achievement",
                    xp = achievement.xpReward,
                ),
            )
        }
        challengeRewardRow(rewards.completedChallenges)?.let(::add)
        rejectedRides.toDroppedRideNotices().forEachIndexed { index, notice ->
            add(
                ExploreRewardRow(
                    id = "dropped-$index-${notice.title}",
                    kind = ExploreRewardRowKind.DROPPED_RIDE,
                    title = notice.title,
                    subtitle = notice.reason,
                    xp = null,
                ),
            )
        }
    }
}

private fun territoryRewardRows(
    territoryAchievements: List<Achievement>,
    updatedTerritories: List<TerritoryProgressDelta>,
    progression: PlayerProgression,
): List<ExploreRewardRow> {
    val territoryNames = buildMap {
        progression.territoryProgress.forEach { put(it.territory.id, it.territory.name) }
        updatedTerritories.forEach { put(it.territory.id, it.territory.name) }
    }
    return territoryAchievements
        .groupBy { it.territoryId.orEmpty() }
        .entries
        .map { (territoryId, achievements) ->
            val isClaimed = achievements.any { it.id == ProgressionEngine.territoryClaimAchievementId(territoryId) }
            val name = territoryNames[territoryId]
                ?: achievements.first().title.removePrefix("Claim ").removePrefix("Explore ")
            ExploreRewardRow(
                id = "territory-$territoryId",
                kind = if (isClaimed) {
                    ExploreRewardRowKind.TERRITORY_CLAIMED
                } else {
                    ExploreRewardRowKind.TERRITORY_EXPLORED
                },
                title = name,
                subtitle = if (isClaimed) "Territory claimed" else "Territory explored",
                xp = achievements.sumOf(Achievement::xpReward),
            )
        }
        .sortedByDescending { it.kind == ExploreRewardRowKind.TERRITORY_CLAIMED }
}

private fun challengeRewardRow(challenges: List<SuggestedChallenge>): ExploreRewardRow? = when {
    challenges.isEmpty() -> null
    challenges.size == 1 -> {
        val challenge = challenges.single()
        ExploreRewardRow(
            id = "challenge-${challenge.id}",
            kind = ExploreRewardRowKind.CHALLENGE,
            title = challenge.title,
            subtitle = "Challenge done",
            xp = challenge.xpReward,
        )
    }

    else -> ExploreRewardRow(
        id = "challenges-${challenges.joinToString("-") { it.id }}",
        kind = ExploreRewardRowKind.CHALLENGE,
        title = "${challenges.size} challenges done",
        subtitle = formatGroupedChallengesSubtitle(challenges),
        xp = challenges.sumOf(SuggestedChallenge::xpReward),
    )
}

private fun formatGroupedChallengesSubtitle(challenges: List<SuggestedChallenge>): String {
    val parts = challenges.map { challenge ->
        when (challenge.id) {
            ProgressionEngine.CHALLENGE_FIRST_JOURNEY -> "your first journey"
            ProgressionEngine.CHALLENGE_DISCOVER_3 -> "3 stops"
            ProgressionEngine.CHALLENGE_FIRST_TERRITORY_MILESTONE -> "a territory"
            ProgressionEngine.CHALLENGE_TWO_TERRITORIES -> "2 territories"
            ProgressionEngine.CHALLENGE_DISCOVER_8 -> "8 stops"
            ProgressionEngine.CHALLENGE_FOUR_TERRITORIES -> "4 territories"
            ProgressionEngine.CHALLENGE_CLAIM_TERRITORY -> "claiming a territory"
            else -> challenge.title.lowercaseFirst()
        }
    }
    val joined = when (parts.size) {
        0 -> ""
        1 -> parts.single()
        2 -> "${parts[0]} and ${parts[1]}"
        else -> "${parts.dropLast(1).joinToString(", ")}, and ${parts.last()}"
    }
    return joined.replaceFirstChar { it.uppercase(Locale.ROOT) }
}

/**
 * Picks the **Territory** shown in the top HUD Territory Pill (`DESIGN.md` §7.3): a claimed or
 * explored Territory first, otherwise the one with the most new stops, falling back to the
 * Territory containing the most stops of this journey (for repeat journeys).
 */
private fun selectFeaturedTerritory(
    journey: Journey,
    updatedTerritories: List<TerritoryProgressDelta>,
    progression: PlayerProgression,
): ExploreRewardTerritory? {
    val updated = updatedTerritories
        .withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<TerritoryProgressDelta>> { it.value.newlyClaimed }
                .thenByDescending { it.value.newlyReachedMilestone }
                .thenByDescending { it.value.newDiscoveredCount - it.value.previousDiscoveredCount }
                .thenBy { it.index },
        )
        .firstOrNull()
        ?.value
    return if (updated != null) {
        val claim = updated.territory.claimDiscoveryCount
        ExploreRewardTerritory(
            id = updated.territory.id,
            name = updated.territory.name,
            previousDiscoveredCount = updated.previousDiscoveredCount.coerceAtMost(claim),
            newDiscoveredCount = updated.newDiscoveredCount.coerceAtMost(claim),
            milestoneCount = updated.territory.targetDiscoveryCount,
            claimCount = claim,
        )
    } else {
        fallbackJourneyTerritory(journey, progression)
    }
}

private fun fallbackJourneyTerritory(
    journey: Journey,
    progression: PlayerProgression,
): ExploreRewardTerritory? {
    val fallbackTerritoryId = journey.visitedStops
        .mapNotNull { stop -> progression.discoveries[stop.transitLocationId]?.territoryId }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
    val progress = fallbackTerritoryId?.let { id ->
        progression.territoryProgress.firstOrNull { it.territory.id == id }
    }
    return progress?.let {
        val shownCount = it.discoveredCount.coerceAtMost(it.claimCount)
        ExploreRewardTerritory(
            id = it.territory.id,
            name = it.territory.name,
            previousDiscoveredCount = shownCount,
            newDiscoveredCount = shownCount,
            milestoneCount = it.targetCount,
            claimCount = it.claimCount,
        )
    }
}

private fun String.lowercaseFirst(): String = replaceFirstChar { it.lowercase(Locale.ROOT) }
