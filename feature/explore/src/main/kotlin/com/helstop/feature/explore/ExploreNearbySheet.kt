package com.helstop.feature.explore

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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopHairlineDivider
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopListRow
import com.helstop.core.designsystem.HelStopModeBadge
import com.helstop.core.designsystem.HelStopProgressBar
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.designsystem.SpaceGroteskFontFamily
import com.helstop.core.designsystem.compactLabel
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.dominantTransitMode

internal val NearbySheetPeekHeight: Dp = 176.dp

/**
 * Street Tactile Nearby sheet (`DESIGN.md` §7.1): `24.dp` top corners, `1.5.dp` asphalt ink top
 * border, chunky drag pill, compact network progress strip, and quiet `HelStopListRow` stops
 * separated by `1.dp` hairline dividers (no nested cards). [emptyContent] replaces the stops when
 * there are none. The sheet is never shorter than its peek height, so it always reaches the bottom.
 */
@Composable
internal fun ExploreNearbySheetContent(
    stops: List<ExploreStop>,
    selectedStopId: String?,
    progression: PlayerProgression,
    expanded: Boolean,
    maxSheetHeight: Dp,
    onToggleExpand: () -> Unit,
    onSelectStop: (String) -> Unit,
    modifier: Modifier = Modifier,
    emptyContent: @Composable () -> Unit,
) {
    val colors = HelStopTheme.colors
    val sheetShape = RoundedCornerShape(
        topStart = HelStopDimens.RadiusSheet,
        topEnd = HelStopDimens.RadiusSheet,
    )
    val undiscoveredCount = remember(stops) { stops.count { !it.discovered } }
    val horizontalCutoutInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NearbySheetPeekHeight, max = maxSheetHeight)
            .clip(sheetShape)
            .background(colors.surface)
            .border(BorderStroke(HelStopDimens.BorderStrong, colors.borderStrong), sheetShape)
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
            stopCount = stops.size,
            undiscoveredCount = undiscoveredCount,
            expanded = expanded,
            onToggleExpand = onToggleExpand,
        )

        CompactNetworkProgressStrip(
            progression = progression,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HelStopDimens.Space16)
                .padding(bottom = HelStopDimens.Space8),
        )

        HelStopHairlineDivider()
        if (stops.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HelStopDimens.Space16, vertical = HelStopDimens.Space12),
            ) {
                emptyContent()
            }
        } else {
            LazyColumn(
                state = rememberNearestFirstListState(stops),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = stops,
                    key = { _, stop -> stop.item.location.id },
                    contentType = { _, _ -> "nearby_stop" },
                ) { index, stop ->
                    NearbyStopListRow(
                        stop = stop,
                        selected = stop.item.location.id == selectedStopId,
                        showBottomDivider = index < stops.lastIndex,
                        onClick = { onSelectStop(stop.item.location.id) },
                    )
                }
            }
        }
    }
}

/**
 * A list at the top stays at the top when [stops] change. Rows otherwise keep their place by key,
 * which hides nearer stops that load in above the first row. A list the player scrolled stays put.
 */
@Composable
private fun rememberNearestFirstListState(stops: List<ExploreStop>): LazyListState {
    val listState = rememberLazyListState()
    SideEffect(listState, stops) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
            listState.requestScrollToItem(0)
        }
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
    val colors = HelStopTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = HelStopDimens.Space16, end = HelStopDimens.Space8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
        ) {
            Text(
                text = "Nearby stops",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                maxLines = 1,
            )
            if (undiscoveredCount > 0) {
                HelStopXpPill(
                    text = "$undiscoveredCount new",
                    soft = true,
                )
            }
        }
        if (stopCount > 1) {
            Box(
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = HelStopDimens.MinTouchTarget,
                        minHeight = HelStopDimens.MinTouchTarget,
                    )
                    .clip(RoundedCornerShape(HelStopDimens.RadiusPill))
                    .clickable(role = Role.Button, onClick = onToggleExpand)
                    .padding(horizontal = HelStopDimens.Space12, vertical = HelStopDimens.Space8)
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
    progression: PlayerProgression,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val summaryText = if (progression.trackedNetworkTotalCount > 0) {
        "${progression.trackedNetworkDiscoveredCount} / ${progression.trackedNetworkTotalCount} stops"
    } else {
        "${progression.discoveredLocationCount} discovered"
    }
    val exploredFraction = if (progression.trackedNetworkTotalCount > 0) {
        progression.trackedNetworkDiscoveredCount.toFloat() / progression.trackedNetworkTotalCount
    } else {
        0f
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space4),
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
            HelStopTabularText(
                text = summaryText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.inkPrimary,
                maxLines = 1,
            )
        }
        HelStopProgressBar(
            progress = exploredFraction,
            height = HelStopDimens.MiniProgressTrackHeight,
            fillColor = colors.action,
        )
    }
}

@Composable
private fun NearbyStopListRow(
    stop: ExploreStop,
    selected: Boolean,
    showBottomDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = stop.item
    val colors = HelStopTheme.colors
    val primaryMode = item.location.modes.dominantTransitMode()
    val modeColors = colors.modeColors(primaryMode)
    val kindLabel = when (item.location.kind) {
        TransitLocationKind.STATION -> "Station"
        TransitLocationKind.STOP -> "Stop"
    }
    val modesLabel = item.location.modes
        .joinToString(" · ") { it.compactLabel }
        .ifEmpty { kindLabel }
    val subtitle = "$modesLabel · ${item.walkingDistanceMeters} m away"

    HelStopListRow(
        title = item.location.name,
        subtitle = subtitle,
        selected = selected,
        showBottomDivider = showBottomDivider,
        dividerStartIndent = HelStopDimens.Space16,
        contentPadding = PaddingValues(horizontal = HelStopDimens.Space16, vertical = 10.dp),
        leading = { HelStopModeBadge(mode = primaryMode) },
        trailing = {
            if (stop.discovered) {
                DiscoveredModeCheckBadge(
                    fill = modeColors.fill,
                    onFill = modeColors.onFill,
                )
            } else {
                HelStopXpPill(text = "+10 XP")
            }
        },
        onClick = onClick,
        modifier = modifier
            .background(if (selected) colors.actionSoft else colors.surface)
            .testTag(ExploreTestTags.nearbyStopRow(item.location.id)),
    )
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
            .border(HelStopDimens.BorderStrong, HelStopTheme.colors.borderStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = HelStopIcons.Check,
            contentDescription = "Discovered",
            modifier = Modifier.size(14.dp),
            tint = onFill,
        )
    }
}
