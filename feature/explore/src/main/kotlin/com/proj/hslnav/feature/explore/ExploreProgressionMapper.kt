package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.SuggestedChallenge

internal fun PlayerProgression.toExploreProgressUiModel(
    currentTerritoryId: String?,
    currentTerritoryFallbackClaimCount: Int = 0,
): ExploreProgressUiModel {
    val currentTerritoryProgress = currentTerritoryId?.let { id ->
        territoryProgress.firstOrNull { it.territory.id == id }
    }
    return ExploreProgressUiModel(
        playerLevel = level.level,
        totalXp = totalXp,
        xpIntoCurrentLevel = level.xpIntoCurrentLevel,
        xpNeededForNextLevel = level.xpNeededForNextLevel,
        discoveredLocationsCount = discoveredLocationCount,
        trackedNetworkDiscoveredCount = trackedNetworkDiscoveredCount,
        trackedNetworkTotalCount = trackedNetworkTotalCount,
        territoryDiscoveredCount = currentTerritoryProgress?.discoveredCount ?: 0,
        territoryClaimCount = currentTerritoryProgress?.claimCount ?: currentTerritoryFallbackClaimCount,
        activeChallenge = activeSuggestedChallenge?.toExploreSuggestedChallengeUiModel(),
        hasCompletedAllChallenges = activeSuggestedChallenge == null && completedChallenges.isNotEmpty(),
    )
}

internal fun PlayerProgression.toDiscoveredLocationIds(): Set<String> = buildSet {
    discoveries.forEach { (locationId, discovered) ->
        add(locationId)
        addAll(discovered.exactStopIds)
    }
}

internal fun SuggestedChallenge.toExploreSuggestedChallengeUiModel(): ExploreSuggestedChallengeUiModel =
    ExploreSuggestedChallengeUiModel(
        id = id,
        title = title,
        description = description,
        currentCount = currentCount,
        targetCount = targetCount,
        xpReward = xpReward,
    )
