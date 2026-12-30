package com.proj.hslnav.feature.journey

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavProgressBar
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.HslNavXpPill
import com.proj.hslnav.core.model.Achievement
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.SuggestedChallenge
import com.proj.hslnav.core.model.TerritoryProgressDelta
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.dominantTransitMode

@Composable
internal fun Discoveries(locations: List<TransitLocation>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
        SectionTitle(
            when (locations.size) {
                0 -> "No new discoveries this time"
                1 -> "1 new discovery"
                else -> "${locations.size} new discoveries"
            },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
        ) {
            locations.forEach { DiscoveryPill(it) }
        }
    }
}

@Composable
private fun DiscoveryPill(location: TransitLocation, modifier: Modifier = Modifier) {
    val colors = HslNavTheme.colors
    val modeColors = colors.modeColors(location.modes.dominantTransitMode().toModeTone())
    Row(
        modifier = modifier
            .background(modeColors.soft, CircleShape)
            .border(HslNavDimens.BorderStrong, colors.borderStrong, CircleShape)
            .padding(horizontal = HslNavDimens.Space12, vertical = HslNavDimens.Space4),
        horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(8.dp).background(modeColors.fill, CircleShape))
        Text(text = location.name, style = MaterialTheme.typography.labelMedium, color = modeColors.onSoft)
    }
}

@Composable
internal fun Territories(territories: List<TerritoryProgressDelta>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
        SectionTitle("Territories")
        territories.forEach { progress ->
            val claimCount = progress.territory.claimDiscoveryCount
            val discoveredCount = progress.newDiscoveredCount.coerceAtMost(claimCount)
            Column(verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = progress.territory.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = HslNavTheme.colors.inkPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    val reached = when {
                        progress.newlyClaimed -> "Claimed!"
                        progress.newlyReachedMilestone -> "Milestone!"
                        else -> null
                    }
                    if (reached != null) HslNavXpPill(text = reached)
                    HslNavTabularText(
                        text = "$discoveredCount / $claimCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = HslNavTheme.colors.inkSecondary,
                    )
                }
                val progressFraction = if (claimCount > 0) {
                    (discoveredCount.toFloat() / claimCount).coerceIn(0f, 1f)
                } else {
                    0f
                }
                HslNavProgressBar(progress = progressFraction)
            }
        }
    }
}

@Composable
internal fun XpEarned(
    rewards: JourneyRewardSummary,
    isRevealed: Boolean,
    modifier: Modifier = Modifier,
) {
    val rollingXp by animateIntAsState(
        targetValue = if (isRevealed) rewards.totalXpEarned else 0,
        animationSpec = tween(durationMillis = 550),
        label = "RollingXp",
    )
    val level = rewards.newLevel
    val previousFraction = if (rewards.leveledUp) 0f else rewards.previousLevel.progressFraction
    HslNavSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HslNavTabularText(
                    text = "+$rollingXp XP",
                    style = MaterialTheme.typography.displaySmall,
                    color = HslNavTheme.colors.inkPrimary,
                    modifier = Modifier.weight(1f),
                )
                HslNavXpPill(text = "LV ${level.level}")
            }
            HslNavProgressBar(
                progress = if (isRevealed) level.progressFraction else previousFraction,
                fillColor = HslNavTheme.colors.reward,
            )
            val levelPrefix = if (rewards.leveledUp) {
                "Level up! You reached level ${level.level}"
            } else {
                "Level ${level.level}"
            }
            HslNavTabularText(
                text = "$levelPrefix · ${level.xpIntoCurrentLevel} / ${level.xpNeededForNextLevel} XP",
                style = MaterialTheme.typography.labelMedium,
                color = HslNavTheme.colors.inkSecondary,
            )
        }
    }
}

@Composable
internal fun Unlocks(
    achievements: List<Achievement>,
    completedChallenges: List<SuggestedChallenge>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
        if (achievements.isNotEmpty()) SectionTitle("Achievements unlocked")
        achievements.forEach { AchievementCard(it) }
        if (completedChallenges.isNotEmpty()) SectionTitle("Challenges completed")
        completedChallenges.forEach { challenge ->
            HslNavListRow(
                title = challenge.title,
                showBottomDivider = true,
                trailing = { HslNavXpPill(text = "+${challenge.xpReward} XP") },
            )
        }
    }
}

@Composable
private fun AchievementCard(achievement: Achievement, modifier: Modifier = Modifier) {
    HslNavSurfaceCard(modifier = modifier.fillMaxWidth(), containerColor = HslNavTheme.colors.rewardSoft) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = achievement.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = HslNavTheme.colors.inkPrimary,
                )
                Text(
                    text = achievement.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = HslNavTheme.colors.inkSecondary,
                )
            }
            HslNavXpPill(text = "+${achievement.xpReward} XP")
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = HslNavTheme.colors.inkPrimary,
        modifier = modifier,
    )
}
