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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavHairlineDivider
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavProgressBar
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.HslNavXpPill
import com.proj.hslnav.core.designsystem.SpaceGroteskFontFamily
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.dominantTransitMode

internal val NearbySheetPeekHeight: Dp = 176.dp

/**
 * Street Tactile Nearby sheet (`DESIGN.md` §7.1): `24.dp` top corners, `1.5.dp` asphalt ink top
 * border, chunky drag pill, compact network progress strip, and quiet `HslNavListRow` stops
 * separated by `1.dp` hairline dividers (no nested cards). [emptyContent] replaces the stops when
 * there are none. The sheet is never shorter than its peek height, so it always reaches the bottom.
 */
@Composable
internal fun ExploreNearbySheetContent(
    items: List<NearbyTransitItem>,
    discoveredLocationIds: Set<String>,
    selectedStopId: String?,
    progress: ExploreProgressUiModel,
    expanded: Boolean,
    maxSheetHeight: Dp,
    onToggleExpand: () -> Unit,
    onSelectStop: (String) -> Unit,
    modifier: Modifier = Modifier,
    emptyContent: @Composable () -> Unit,
) {
    val colors = HslNavTheme.colors
    val sheetShape = RoundedCornerShape(
        topStart = HslNavDimens.RadiusSheet,
        topEnd = HslNavDimens.RadiusSheet,
    )
    val undiscoveredCount = remember(items, discoveredLocationIds) {
        items.count { it.location.id !in discoveredLocationIds }
    }
    val horizontalCutoutInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NearbySheetPeekHeight, max = maxSheetHeight)
            .clip(sheetShape)
            .background(colors.surface)
            .border(BorderStroke(HslNavDimens.BorderStrong, colors.borderStrong), sheetShape)
            .windowInsetsPadding(horizontalCutoutInsets)
            .testTag(ExploreTestTags.NearbySheet),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.hairline),
            )
        }

        NearbySheetHeader(
            stopCount = items.size,
            undiscoveredCount = undiscoveredCount,
            expanded = expanded,
            onToggleExpand = onToggleExpand,
        )

        CompactNetworkProgressStrip(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space16)
                .padding(bottom = HslNavDimens.Space8),
        )

        HslNavHairlineDivider()
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HslNavDimens.Space16, vertical = HslNavDimens.Space12),
            ) {
                emptyContent()
            }
        } else {
            LazyColumn(
                state = rememberNearestFirstListState(items),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.location.id },
                    contentType = { _, _ -> "nearby_stop" },
                ) { index, item ->
                    NearbyStopListRow(
                        item = item,
                        discovered = item.location.id in discoveredLocationIds,
                        selected = item.location.id == selectedStopId,
                        showBottomDivider = index < items.lastIndex,
                        onClick = { onSelectStop(item.location.id) },
                    )
                }
            }
        }
    }
}

/**
 * A list at the top stays at the top when [items] change. Rows otherwise keep their place by key,
 * which hides nearer stops that load in above the first row. A list the player scrolled stays put.
 */
@Composable
private fun rememberNearestFirstListState(items: List<NearbyTransitItem>): LazyListState {
    val listState = rememberLazyListState()
    DisposableEffect(listState, items) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
            listState.requestScrollToItem(0)
        }
        onDispose {}
    }
    return listState
}

@Composable
private fun NearbySheetHeader(
    stopCount: Int,
    undiscoveredCount: Int,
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
                text = "Nearby stops",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                maxLines = 1,
            )
            if (undiscoveredCount > 0) {
                HslNavXpPill(
                    text = "$undiscoveredCount new",
                    soft = true,
                )
            }
        }
        if (stopCount > 1) {
            Box(
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = HslNavDimens.MinTouchTarget,
                        minHeight = HslNavDimens.MinTouchTarget,
                    )
                    .clip(RoundedCornerShape(HslNavDimens.RadiusPill))
                    .clickable(role = Role.Button, onClick = onToggleExpand)
                    .padding(horizontal = HslNavDimens.Space12, vertical = HslNavDimens.Space8)
                    .testTag(ExploreTestTags.NearbySheetToggle),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (expanded) "Less" else "See all",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.actionOnSoft,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CompactNetworkProgressStrip(
    progress: ExploreProgressUiModel,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val summaryText = if (progress.trackedNetworkTotalCount > 0) {
        "${progress.trackedNetworkDiscoveredCount} / ${progress.trackedNetworkTotalCount} stops"
    } else {
        "${progress.discoveredLocationsCount} discovered"
    }
    Column(
        modifier = modifier,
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
                text = summaryText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.inkPrimary,
                maxLines = 1,
            )
        }
        HslNavProgressBar(
            progress = progress.explorationProgressFraction,
            height = HslNavDimens.MiniProgressTrackHeight,
            fillColor = colors.action,
        )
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
    val primaryMode = item.location.modes.dominantTransitMode()
    val modeColors = colors.modeColors(primaryMode.toModeTone())
    val kindLabel = when (item.location.kind) {
        TransitLocationKind.STATION -> "Station"
        TransitLocationKind.STOP -> "Stop"
    }
    val modesLabel = item.location.modes
        .map(TransitMode::displayLabel)
        .joinToString(" · ")
        .ifEmpty { kindLabel }
    val subtitle = "$modesLabel · ${item.walkingDistanceMeters} m away"

    HslNavListRow(
        title = item.location.name,
        subtitle = subtitle,
        selected = selected,
        showBottomDivider = showBottomDivider,
        dividerStartIndent = HslNavDimens.Space16,
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space16, vertical = 10.dp),
        leading = {
            ModeBadgeSquare(
                code = primaryMode.badgeShortCode(),
                fill = modeColors.fill,
                onFill = modeColors.onFill,
            )
        },
        trailing = {
            if (discovered) {
                DiscoveredModeCheckBadge(
                    fill = modeColors.fill,
                    onFill = modeColors.onFill,
                )
            } else {
                HslNavXpPill(text = "+10 XP")
            }
        },
        onClick = onClick,
        modifier = modifier
            .background(if (selected) colors.actionSoft else colors.surface)
            .testTag(ExploreTestTags.nearbyStopRow(item.location.id)),
    )
}

@Composable
private fun ModeBadgeSquare(
    code: String,
    fill: androidx.compose.ui.graphics.Color,
    onFill: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(shape)
            .background(fill)
            .border(HslNavDimens.BorderStrong, HslNavTheme.colors.borderStrong, shape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = code,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                lineHeight = 14.sp,
            ),
            color = onFill,
            maxLines = 1,
        )
    }
}

@Composable
private fun DiscoveredModeCheckBadge(
    fill: androidx.compose.ui.graphics.Color,
    onFill: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(fill)
            .border(HslNavDimens.BorderStrong, HslNavTheme.colors.borderStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = HslNavIcons.Check,
            contentDescription = "Discovered",
            modifier = Modifier.size(14.dp),
            tint = onFill,
        )
    }
}
