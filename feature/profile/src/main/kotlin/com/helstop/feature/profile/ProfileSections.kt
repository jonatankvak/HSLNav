package com.helstop.feature.profile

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
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopHairlineDivider
import com.helstop.core.designsystem.HelStopProgressBar
import com.helstop.core.designsystem.HelStopSurfaceCard
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.designsystem.fullLabel
import com.helstop.core.model.Achievement
import com.helstop.core.model.ModeStopCatalogProgress
import com.helstop.core.model.PlayerLevel
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.TerritoryProgress

@Composable
internal fun LevelCard(level: PlayerLevel, modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    HelStopSurfaceCard(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        floatingOverMap = true,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(colors.reward, CircleShape)
                    .border(HelStopDimens.BorderStrong, colors.borderStrong, CircleShape)
                    // The text next to the emblem already says the level.
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                HelStopTabularText(
                    text = "${level.level}",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.onReward,
                )
            }
            Column {
                HelStopTabularText(
                    text = "Level ${level.level}",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary,
                )
                HelStopTabularText(
                    text = "${level.totalXp} XP in total",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.height(HelStopDimens.Space16))
        HelStopProgressBar(progress = level.progressFraction, fillColor = colors.reward)
        Spacer(modifier = Modifier.height(HelStopDimens.Space8))
        HelStopTabularText(
            text = "${level.xpIntoCurrentLevel} / ${level.xpNeededForNextLevel} XP to level ${level.level + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkSecondary,
        )
    }
}

@Composable
internal fun DiscoverySummary(progression: PlayerProgression, modifier: Modifier = Modifier) {
    HelStopSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
            Row(horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
                Metric(progression.discoveredLocationCount, "Stops and stations", Modifier.weight(1f))
                Metric(progression.journeysCount, "Journeys", Modifier.weight(1f))
            }
            HelStopHairlineDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
                Metric(progression.exploredTerritoriesCount, "Territories explored", Modifier.weight(1f))
                Metric(progression.claimedTerritoriesCount, "Territories claimed", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Metric(value: Int, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        HelStopTabularText(
            text = "$value",
            style = MaterialTheme.typography.displaySmall,
            color = HelStopTheme.colors.inkPrimary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = HelStopTheme.colors.inkSecondary,
        )
    }
}

@Composable
internal fun ModeBreakdown(modeProgress: List<ModeStopCatalogProgress>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
        SectionTitle("Stops by transport mode")
        modeProgress.forEach { progress ->
            ProgressRow(
                title = progress.mode.transitMode.fullLabel,
                count = progress.discoveredCount,
                total = progress.totalCount,
                fraction = progress.completionFraction,
                fillColor = HelStopTheme.colors.modeColors(progress.mode.transitMode).fill,
            )
        }
    }
}

@Composable
internal fun Territories(territoryProgress: List<TerritoryProgress>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
        SectionTitle("Territories")
        territoryProgress.forEach { progress ->
            ProgressRow(
                title = progress.territory.name,
                count = progress.discoveredCount.coerceAtMost(progress.claimCount),
                total = progress.claimCount,
                fraction = progress.progressFraction,
                fillColor = HelStopTheme.colors.action,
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
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space4),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = HelStopTheme.colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            if (status != null) HelStopXpPill(text = status)
            HelStopTabularText(
                text = "$count / $total",
                style = MaterialTheme.typography.labelMedium,
                color = HelStopTheme.colors.inkSecondary,
            )
        }
        HelStopProgressBar(progress = fraction, fillColor = fillColor)
    }
}

@Composable
internal fun Achievements(achievements: List<Achievement>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
        SectionTitle("Achievements")
        achievements.chunked(2).forEach { pair ->
            // Both stamps in a row are as tall as the taller one.
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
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
    val colors = HelStopTheme.colors
    val isUnlocked = achievement.isUnlocked
    HelStopSurfaceCard(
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
        Spacer(modifier = Modifier.height(HelStopDimens.Space8).weight(1f))
        if (isUnlocked) {
            HelStopXpPill(text = "+${achievement.xpReward} XP")
        } else {
            HelStopTabularText(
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
        color = HelStopTheme.colors.inkPrimary,
        modifier = modifier.semantics { heading() },
    )
}
