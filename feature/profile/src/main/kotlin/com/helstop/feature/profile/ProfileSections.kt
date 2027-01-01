package com.helstop.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopHairlineDivider
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopProgressBar
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.designsystem.fullLabel
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.model.Achievement
import com.helstop.core.model.ModeStopCatalogProgress
import com.helstop.core.model.TrackedMode

@Composable
internal fun Achievements(achievements: List<Achievement>, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        SectionTitle("Achievements")
        achievements.forEach { AchievementRow(it) }
    }
}

@Composable
private fun AchievementRow(achievement: Achievement, modifier: Modifier = Modifier) {
    val isLargeText = isLargeText()
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            stateDescription = if (achievement.isUnlocked) "Unlocked" else "Locked"
        },
    ) {
        Row(
            modifier = Modifier.padding(vertical = if (isLargeText) HelStopDimens.Space12 else 9.dp),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isLargeText) AchievementBadge(isUnlocked = achievement.isUnlocked)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = achievement.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = HelStopTheme.colors.inkPrimary,
                )
                Text(
                    text = achievement.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = HelStopTheme.colors.inkSecondary,
                )
                if (isLargeText) {
                    AchievementValue(achievement, Modifier.padding(top = HelStopDimens.Space4))
                }
            }
            if (!isLargeText) AchievementValue(achievement)
        }
        HelStopHairlineDivider()
    }
}

/** What it gave, or how far the player is. */
@Composable
private fun AchievementValue(achievement: Achievement, modifier: Modifier = Modifier) {
    if (achievement.isUnlocked) {
        HelStopXpPill(text = "+${achievement.xpReward} XP", modifier = modifier)
    } else {
        HelStopTabularText(
            text = "${achievement.currentCount} of ${achievement.targetCount}",
            style = MaterialTheme.typography.labelMedium,
            color = HelStopTheme.colors.inkMuted,
            modifier = modifier,
        )
    }
}

@Composable
private fun AchievementBadge(isUnlocked: Boolean, modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    Box(
        modifier = modifier
            .size(44.dp)
            .background(if (isUnlocked) colors.reward else Color.Transparent, CircleShape)
            .border(
                width = HelStopDimens.BorderStrong,
                color = if (isUnlocked) colors.borderStrong else colors.undiscoveredPin,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isUnlocked) HelStopIcons.Achieved else HelStopIcons.Locked,
            contentDescription = null,
            tint = if (isUnlocked) colors.onReward else colors.inkMuted,
            modifier = Modifier.size(if (isUnlocked) 22.dp else 20.dp),
        )
    }
}

@Composable
internal fun StopsByMode(modeProgress: List<ModeStopCatalogProgress>, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        SectionTitle("Stops by mode")
        modeProgress.sortedBy { ModeOrder.indexOf(it.mode) }.forEach { ModeRow(it) }
    }
}

@Composable
private fun ModeRow(progress: ModeStopCatalogProgress, modifier: Modifier = Modifier) {
    val mode = progress.mode.transitMode
    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = mode.fullLabel,
                style = MaterialTheme.typography.titleSmall,
                color = HelStopTheme.colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            HelStopTabularText(
                text = "${progress.discoveredCount} of ${progress.totalCount}",
                style = MaterialTheme.typography.labelMedium,
                color = HelStopTheme.colors.inkMuted,
            )
        }
        HelStopProgressBar(
            progress = progress.completionFraction,
            fillColor = HelStopTheme.colors.modeColors(mode).fill,
        )
    }
}

private val ModeOrder = listOf(TrackedMode.METRO, TrackedMode.TRAM, TrackedMode.COMMUTER_RAIL, TrackedMode.FERRY)

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = HelStopTheme.colors.inkPrimary,
        modifier = modifier.semantics { heading() },
    )
}
