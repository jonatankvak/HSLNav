package com.proj.hslnav.feature.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavHairlineDivider
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavProgressBar
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

internal val NearbySheetPeekHeight: Dp = 204.dp

/**
 * Flat white Nearby sheet content rendered inside Material 3's standard `BottomSheetScaffold`.
 */
@Composable
internal fun ExploreNearbySheetContent(
    items: List<NearbyTransitItem>,
    selectedStopId: String?,
    progress: SimulatedExplorationProgress,
    expanded: Boolean,
    maxSheetHeight: Dp,
    onToggleExpand: () -> Unit,
    onSelectStop: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val sheetShape = RoundedCornerShape(
        topStart = HslNavDimens.RadiusSheet,
        topEnd = HslNavDimens.RadiusSheet,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxSheetHeight)
            .clip(sheetShape)
            .background(colors.surface)
            .border(BorderStroke(HslNavDimens.Hairline, colors.hairline), sheetShape)
            .testTag(ExploreTestTags.NearbySheet),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = HslNavDimens.Space8),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.hairline),
            )
        }

        NearbySheetHeader(
            stopCount = items.size,
            expanded = expanded,
            onToggleExpand = onToggleExpand,
        )

        CompactProgressStrip(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space16)
                .padding(bottom = HslNavDimens.Space8),
        )

        if (items.isNotEmpty()) {
            HslNavHairlineDivider()
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.location.id },
                ) { index, item ->
                    NearbyStopListRow(
                        item = item,
                        discovered = ExploreUiState.isSimulatedDiscovered(item.location.id, index),
                        selected = item.location.id == selectedStopId,
                        showBottomDivider = index < items.lastIndex,
                        onClick = { onSelectStop(item.location.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NearbySheetHeader(
    stopCount: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = HslNavDimens.Space16, end = HslNavDimens.Space8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
        ) {
            Text(
                text = "Nearby",
                style = MaterialTheme.typography.titleSmall,
                color = colors.inkPrimary,
                maxLines = 1,
            )
            HslNavTabularText(
                text = "$stopCount",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkMuted,
                maxLines = 1,
            )
        }
        if (stopCount > 1) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(HslNavDimens.RadiusPill))
                    .clickable(role = Role.Button, onClick = onToggleExpand)
                    .padding(horizontal = HslNavDimens.Space12, vertical = HslNavDimens.Space8)
                    .testTag(ExploreTestTags.NearbySheetToggle),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (expanded) "Less" else "See all",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CompactProgressStrip(
    progress: SimulatedExplorationProgress,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    Column(
        modifier = modifier.testTag(ExploreTestTags.ProgressChallengeCard),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Network explored",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSecondary,
                maxLines = 1,
            )
            HslNavTabularText(
                text = "${progress.discoveredStopsCount} / ${progress.totalAreaStopsCount} stops",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkPrimary,
                maxLines = 1,
            )
        }
        HslNavProgressBar(progress = progress.explorationProgressFraction)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Suggested challenge · ${progress.challengeTitle}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(HslNavDimens.Space8))
            val challengeBadge = "${progress.challengeCurrentCount}/${progress.challengeTargetCount}" +
                " · +${progress.challengeXpReward} XP"
            HslNavTabularText(
                text = challengeBadge,
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentOnSoft,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(HslNavDimens.RadiusPill))
                    .background(colors.accentSoft)
                    .padding(horizontal = HslNavDimens.Space8, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun NearbyStopListRow(
    item: NearbyTransitItem,
    discovered: Boolean,
    selected: Boolean,
    showBottomDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val kindLabel = when (item.location.kind) {
        TransitLocationKind.STATION -> "Station"
        TransitLocationKind.STOP -> "Stop"
    }
    val modesLabel = item.location.modes
        .map(TransitMode::displayLabel)
        .joinToString(" · ")
    val subtitle = if (modesLabel.isNotEmpty()) "$kindLabel · $modesLabel" else kindLabel

    HslNavListRow(
        title = item.location.name,
        subtitle = subtitle,
        showBottomDivider = showBottomDivider,
        dividerStartIndent = HslNavDimens.Space16,
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space16, vertical = 10.dp),
        leading = {
            DiscoveryStatusDot(discovered = discovered)
        },
        trailing = {
            HslNavTabularText(
                text = "${item.walkingDistanceMeters} m",
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.accentOnSoft else colors.inkMuted,
                maxLines = 1,
            )
        },
        onClick = onClick,
        modifier = modifier
            .background(if (selected) colors.accentSoft else colors.surface)
            .testTag(ExploreTestTags.nearbyStopRow(item.location.id)),
    )
}

@Composable
private fun DiscoveryStatusDot(
    discovered: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val dotModifier = if (discovered) {
        modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(colors.accent)
    } else {
        modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .border(width = 1.5.dp, color = colors.undiscoveredPin, shape = CircleShape)
    }
    Box(modifier = dotModifier)
}
