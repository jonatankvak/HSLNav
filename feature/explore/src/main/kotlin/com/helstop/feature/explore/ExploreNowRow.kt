package com.helstop.feature.explore

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopModeBadge
import com.helstop.core.designsystem.HelStopProgressRing
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.model.dominantTransitMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The one thing that matters now, at the top of the **Explore Panel**. */
@Immutable
sealed interface ExploreNowRow {
    /** What the player is encouraged to reach next. */
    data class Goal(
        val eyebrow: String,
        val title: String,
        val currentCount: Int,
        val targetCount: Int,
        val xpReward: Int,
    ) : ExploreNowRow

    data class SelectedStop(val stop: ExploreStop) : ExploreNowRow
}

/** Above this font scale, the badges go away and their numbers become text (`DESIGN.md` §7.1). */
private const val MAX_FONT_SCALE_WITH_BADGES = 1.3f

@Composable
@ReadOnlyComposable
internal fun isPanelTextLarge(): Boolean = LocalDensity.current.fontScale > MAX_FONT_SCALE_WITH_BADGES

@Composable
internal fun ExploreNowRow(
    row: ExploreNowRow,
    showDistance: Boolean,
    onDeselectStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (row) {
        is ExploreNowRow.Goal -> GoalRow(goal = row, modifier = modifier.testTag(ExploreTestTags.GoalRow))

        is ExploreNowRow.SelectedStop -> SelectedStopRow(
            stop = row.stop,
            showDistance = showDistance,
            onClose = onDeselectStop,
            modifier = modifier.testTag(ExploreTestTags.SelectedStopRow),
        )
    }
}

@Composable
private fun GoalRow(
    goal: ExploreNowRow.Goal,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val isTextLarge = isPanelTextLarge()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HelStopDimens.PanelBadgeSize)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
    ) {
        if (!isTextLarge) HelStopProgressRing(currentCount = goal.currentCount, targetCount = goal.targetCount)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (isTextLarge) HelStopDimens.Space4 else 0.dp),
        ) {
            Text(
                text = goal.eyebrow,
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkMuted,
            )
            Text(
                text = goal.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
            if (isTextLarge) {
                HelStopTabularText(
                    text = "${goal.currentCount} of ${goal.targetCount} · +${goal.xpReward} XP",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
        }
        if (!isTextLarge) HelStopXpPill(text = "+${goal.xpReward} XP")
    }
}

@Composable
private fun SelectedStopRow(
    stop: ExploreStop,
    showDistance: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val isTextLarge = isPanelTextLarge()
    val mode = stop.item.location.modes.dominantTransitMode()
    val details = listOfNotNull(
        stop.modesText,
        stop.distanceText.takeIf { showDistance },
        stop.discoveredAtEpochMillis?.let { "since ${dayAndMonthText(it)}" },
        "+10 XP".takeIf { isTextLarge && !stop.discovered },
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HelStopDimens.PanelBadgeSize),
        verticalAlignment = if (isTextLarge) Alignment.Top else Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
        ) {
            if (!isTextLarge) HelStopModeBadge(mode = mode, large = true, filled = stop.discovered)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (isTextLarge) HelStopDimens.Space4 else 0.dp),
            ) {
                Text(
                    text = stop.item.location.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary,
                )
                HelStopTabularText(
                    text = details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
            if (!isTextLarge) StopRewardBadge(stop)
        }
        PanelCloseButton(contentDescription = "Close stop details", onClick = onClose)
    }
}

/** The `48.dp` target ends closer to the edge than the other rows, so that the icon lines up with them. */
@Composable
private fun PanelCloseButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .offset(x = HelStopDimens.Space12)
            .size(HelStopDimens.MinTouchTarget),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = HelStopIcons.Close,
                contentDescription = contentDescription,
                tint = HelStopTheme.colors.inkPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Such as *29 Dec*, in the order and language of the phone. */
@Composable
private fun dayAndMonthText(epochMillis: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(epochMillis, locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(epochMillis))
    }
}
