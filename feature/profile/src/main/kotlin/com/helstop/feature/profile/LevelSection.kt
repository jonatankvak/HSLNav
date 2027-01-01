package com.helstop.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopProgressBar
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.model.PlayerLevel
import com.helstop.core.model.PlayerProgression

internal val LevelEmblemSize = 64.dp
internal val LargeTextLevelEmblemSize = 84.dp
internal val LevelTrackHeight = 10.dp

@Composable
internal fun Level(level: PlayerLevel, modifier: Modifier = Modifier) {
    // One item for TalkBack: the level, what is missing, and the percentage.
    val merged = modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
    if (isLargeText()) {
        Column(modifier = merged, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8)) {
            LevelEmblem(level.level, size = LargeTextLevelEmblemSize, textSize = 42.dp)
            LevelProgress(level)
        }
    } else {
        Row(
            modifier = merged,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LevelEmblem(level.level, size = LevelEmblemSize, textSize = 30.dp)
            LevelProgress(level)
        }
    }
}

/** The number does not grow with the font scale, because the circle does not either. */
@Composable
private fun LevelEmblem(level: Int, size: Dp, textSize: Dp, modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    val fontSize = with(LocalDensity.current) { textSize.toSp() }
    Box(
        modifier = modifier
            .size(size)
            .background(colors.reward, CircleShape)
            .border(HelStopDimens.BorderStrong, colors.borderStrong, CircleShape)
            // The text next to it says the level.
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        HelStopTabularText(
            text = "$level",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = fontSize, lineHeight = fontSize),
            color = colors.onReward,
        )
    }
}

@Composable
private fun LevelProgress(level: PlayerLevel, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        HelStopTabularText(
            text = "Level ${level.level}",
            style = MaterialTheme.typography.headlineSmall,
            color = HelStopTheme.colors.inkPrimary,
        )
        HelStopTabularText(
            text = "${level.xpNeededForNextLevel - level.xpIntoCurrentLevel} XP to level ${level.level + 1}",
            style = MaterialTheme.typography.bodySmall,
            color = HelStopTheme.colors.inkSecondary,
        )
        Spacer(modifier = Modifier.height(HelStopDimens.Space8))
        HelStopProgressBar(
            progress = level.progressFraction,
            height = LevelTrackHeight,
            fillColor = HelStopTheme.colors.reward,
        )
    }
}

@Composable
internal fun Totals(progression: PlayerProgression, modifier: Modifier = Modifier) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space20)) {
        Total(progression.discoveredLocationCount, if (progression.discoveredLocationCount == 1) "stop" else "stops")
        Total(progression.journeysCount, if (progression.journeysCount == 1) "journey" else "journeys")
        Total(progression.totalXp, "XP")
    }
}

@Composable
private fun Total(value: Int, label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        HelStopTabularText(
            text = "$value",
            style = MaterialTheme.typography.headlineSmall,
            color = HelStopTheme.colors.inkPrimary,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = HelStopTheme.colors.inkPrimary,
            modifier = Modifier.alignByBaseline(),
        )
    }
}
