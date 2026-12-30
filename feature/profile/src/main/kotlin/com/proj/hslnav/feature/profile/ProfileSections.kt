package com.proj.hslnav.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavHairlineDivider
import com.proj.hslnav.core.designsystem.HslNavModeTone
import com.proj.hslnav.core.designsystem.HslNavProgressBar
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.HslNavXpPill
import com.proj.hslnav.core.model.Achievement
import com.proj.hslnav.core.model.ModeStopCatalogProgress
import com.proj.hslnav.core.model.PlayerLevel
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TerritoryProgress
import com.proj.hslnav.core.model.TrackedMode

@Composable
internal fun LevelCard(level: PlayerLevel, modifier: Modifier = Modifier) {
    val colors = HslNavTheme.colors
    HslNavSurfaceCard(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        floatingOverMap = true,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(colors.reward, CircleShape)
                    .border(HslNavDimens.BorderStrong, colors.borderStrong, CircleShape)
                    // The text next to the emblem already says the level.
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                HslNavTabularText(
                    text = "${level.level}",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.onReward,
                )
            }
            Column {
                HslNavTabularText(
                    text = "Level ${level.level}",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary,
                )
                HslNavTabularText(
                    text = "${level.totalXp} XP in total",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.height(HslNavDimens.Space16))
        HslNavProgressBar(progress = level.progressFraction, fillColor = colors.reward)
        Spacer(modifier = Modifier.height(HslNavDimens.Space8))
        HslNavTabularText(
            text = "${level.xpIntoCurrentLevel} / ${level.xpNeededForNextLevel} XP to level ${level.level + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkSecondary,
        )
    }
}

@Composable
internal fun DiscoverySummary(progression: PlayerProgression, modifier: Modifier = Modifier) {
    HslNavSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
            Row(horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
                Metric(progression.discoveredLocationCount, "Stops and stations", Modifier.weight(1f))
                Metric(progression.journeysCount, "Journeys", Modifier.weight(1f))
            }
            HslNavHairlineDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
                Metric(progression.exploredTerritoriesCount, "Territories explored", Modifier.weight(1f))
                Metric(progression.claimedTerritoriesCount, "Territories claimed", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Metric(value: Int, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        HslNavTabularText(
            text = "$value",
            style = MaterialTheme.typography.displaySmall,
            color = HslNavTheme.colors.inkPrimary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = HslNavTheme.colors.inkSecondary,
        )
    }
}

@Composable
internal fun ModeBreakdown(modeProgress: List<ModeStopCatalogProgress>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
        SectionTitle("Stops by transport mode")
        modeProgress.forEach { progress ->
            ProgressRow(
                title = progress.mode.displayLabel(),
                count = progress.discoveredCount,
                total = progress.totalCount,
                fraction = progress.completionFraction,
                fillColor = HslNavTheme.colors.modeColors(progress.mode.toModeTone()).fill,
            )
        }
    }
}

@Composable
internal fun Territories(territoryProgress: List<TerritoryProgress>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
        SectionTitle("Territories")
        territoryProgress.forEach { progress ->
            ProgressRow(
                title = progress.territory.name,
                count = progress.discoveredCount.coerceAtMost(progress.claimCount),
                total = progress.claimCount,
                fraction = progress.progressFraction,
                fillColor = HslNavTheme.colors.action,
                status = when {
                    progress.isClaimed -> "Claimed"
                    progress.isMilestoneReached -> "Explored"
                    else -> null
                },
            )
        }
    }
}

@Composable
private fun ProgressRow(
    title: String,
    count: Int,
    total: Int,
    fraction: Float,
    fillColor: Color,
    modifier: Modifier = Modifier,
    status: String? = null,
) {
    // Merged so that TalkBack reads the name, count, and percentage together.
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = HslNavTheme.colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            if (status != null) HslNavXpPill(text = status)
            HslNavTabularText(
                text = "$count / $total",
                style = MaterialTheme.typography.labelMedium,
                color = HslNavTheme.colors.inkSecondary,
            )
        }
        HslNavProgressBar(progress = fraction, fillColor = fillColor)
    }
}

@Composable
internal fun Achievements(achievements: List<Achievement>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
        SectionTitle("Achievements")
        achievements.chunked(2).forEach { pair ->
            // Both stamps in a row are as tall as the taller one.
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
            ) {
                pair.forEach { AchievementStamp(it, Modifier.weight(1f).fillMaxHeight()) }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AchievementStamp(achievement: Achievement, modifier: Modifier = Modifier) {
    val colors = HslNavTheme.colors
    val isUnlocked = achievement.isUnlocked
    HslNavSurfaceCard(
        modifier = modifier.semantics(mergeDescendants = true) {
            stateDescription = if (isUnlocked) "Unlocked" else "Locked"
        },
        containerColor = if (isUnlocked) colors.rewardSoft else colors.surfaceSubtle,
        borderColor = if (isUnlocked) colors.borderStrong else colors.hairline,
    ) {
        Text(
            text = achievement.title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isUnlocked) colors.inkPrimary else colors.inkMuted,
        )
        Text(
            text = achievement.description,
            style = MaterialTheme.typography.bodySmall,
            color = if (isUnlocked) colors.inkSecondary else colors.inkMuted,
        )
        Spacer(modifier = Modifier.height(HslNavDimens.Space8).weight(1f))
        if (isUnlocked) {
            HslNavXpPill(text = "+${achievement.xpReward} XP")
        } else {
            HslNavTabularText(
                text = "${achievement.currentCount} / ${achievement.targetCount}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkMuted,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = HslNavTheme.colors.inkPrimary,
        modifier = modifier.semantics { heading() },
    )
}

private fun TrackedMode.displayLabel(): String = when (this) {
    TrackedMode.METRO -> "Metro"
    TrackedMode.FERRY -> "Ferry"
    TrackedMode.COMMUTER_RAIL -> "Commuter Rail"
    TrackedMode.TRAM -> "Tram"
}

private fun TrackedMode.toModeTone(): HslNavModeTone = when (this) {
    TrackedMode.METRO -> HslNavModeTone.Metro
    TrackedMode.FERRY -> HslNavModeTone.Ferry
    TrackedMode.COMMUTER_RAIL -> HslNavModeTone.Rail
    TrackedMode.TRAM -> HslNavModeTone.Tram
}
