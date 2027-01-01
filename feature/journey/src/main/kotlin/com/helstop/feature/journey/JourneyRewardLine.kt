package com.helstop.feature.journey

import com.helstop.core.model.Achievement
import com.helstop.core.model.JourneyRewards
import com.helstop.core.model.SuggestedChallenge
import com.helstop.core.model.TerritoryReward

/** One reward of a **Journey** in words, with the **XP** it gave. */
data class JourneyRewardLine(val text: String, val xp: Int)

/**
 * Every reward, in the order of `DESIGN.md` §7.5. The **XP** of the lines always adds up to
 * [JourneyRewards.totalXp].
 */
internal fun JourneyRewards.toLines(): List<JourneyRewardLine> = listOf(stopsLine()) + otherLines()

/** What the journey found in one line: its new stops and the biggest other reward. Null when it found nothing. */
internal fun JourneyRewards.foundText(): String? = listOfNotNull(
    stopsLine().takeIf { newLocationIds.isNotEmpty() },
    otherLines().firstOrNull(),
).joinToString(" · ", transform = JourneyRewardLine::text).ifEmpty { null }

private fun JourneyRewards.stopsLine() = JourneyRewardLine(
    text = when (newLocationIds.size) {
        0 -> "No new stops"
        1 -> "1 new stop"
        else -> "${newLocationIds.size} new stops"
    },
    xp = discoveryXp + repeatJourneyXp,
)

/** The biggest first. */
private fun JourneyRewards.otherLines(): List<JourneyRewardLine> = buildList {
    territories.sortedByDescending(TerritoryReward::isClaimed).forEach { territory ->
        val change = if (territory.isClaimed) "claimed" else "explored"
        add(JourneyRewardLine("${territory.territoryName} $change", territory.xp))
    }
    achievements.sortedByDescending(Achievement::xpReward).forEach { add(JourneyRewardLine(it.title, it.xpReward)) }
    if (challenges.isNotEmpty()) {
        add(
            JourneyRewardLine(
                text = challenges.singleOrNull()?.title ?: "${challenges.size} challenges done",
                xp = challenges.sumOf(SuggestedChallenge::xpReward),
            ),
        )
    }
}
