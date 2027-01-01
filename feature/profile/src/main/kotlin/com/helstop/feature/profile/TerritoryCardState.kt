package com.helstop.feature.profile

import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.model.Achievement
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.TerritoryProgress

/** How far the player is in a **Territory**, closest to done first. */
internal enum class TerritoryStage {
    Claimed,
    Explored,
    Started,
    NotStarted,
}

/**
 * @param stopsToGo until the **Territory** is explored, or 0 when it is.
 * @param reachedAtEpochMillis when it was claimed, or else explored, or null when it is neither.
 */
internal data class TerritoryCardState(
    val territoryId: String,
    val name: String,
    val stage: TerritoryStage,
    val stopsToGo: Int,
    val reachedAtEpochMillis: Long?,
)

/** Claimed, explored, and then the others by the fewest stops to go. */
internal fun territoryCards(progression: PlayerProgression): List<TerritoryCardState> {
    val unlockedAt = progression.achievements.associate { it.id to it.unlockedAtEpochMillis }
    return progression.territoryProgress
        .map { it.toCard(unlockedAt) }
        .sortedWith(compareBy({ minOf(it.stage, TerritoryStage.Started) }, TerritoryCardState::stopsToGo))
}

private fun TerritoryProgress.toCard(unlockedAt: Map<String, Long?>): TerritoryCardState {
    val stage = when {
        isClaimed -> TerritoryStage.Claimed
        isMilestoneReached -> TerritoryStage.Explored
        discoveredCount > 0 -> TerritoryStage.Started
        else -> TerritoryStage.NotStarted
    }
    return TerritoryCardState(
        territoryId = territory.id,
        name = territory.name,
        stage = stage,
        stopsToGo = (targetCount - discoveredCount).coerceAtLeast(0),
        reachedAtEpochMillis = when (stage) {
            TerritoryStage.Claimed -> unlockedAt[ProgressionEngine.territoryClaimAchievementId(territory.id)]
            TerritoryStage.Explored -> unlockedAt[ProgressionEngine.territoryExploreAchievementId(territory.id)]
            TerritoryStage.Started, TerritoryStage.NotStarted -> null
        },
    )
}

/** *Claimed 11 Dec*, *Explored 6 Dec*, or *2 stops to go*. */
internal fun TerritoryCardState.status(formatDay: (Long) -> String): String {
    val day = reachedAtEpochMillis?.let { " ${formatDay(it)}" }.orEmpty()
    return when (stage) {
        TerritoryStage.Claimed -> "Claimed$day"
        TerritoryStage.Explored -> "Explored$day"
        TerritoryStage.Started, TerritoryStage.NotStarted -> "${counted(stopsToGo, "stop")} to go"
    }
}

/** The ones that no Territory card already shows. */
internal fun achievementsOutsideTerritories(progression: PlayerProgression): List<Achievement> =
    progression.achievements.filter { it.territoryId == null }
