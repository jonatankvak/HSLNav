package com.helstop.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopListRow
import com.helstop.core.designsystem.HelStopModeBadge
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.model.TransitMode
import com.helstop.core.model.dominantTransitMode
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNot

/** The open list of the **Explore Panel**, nearest stop first. */
@Composable
internal fun ExploreStopList(
    stops: List<ExploreStop>,
    stopsLine: ExploreStopsLine,
    selectedStopId: String?,
    onClose: () -> Unit,
    onSelectStop: (String) -> Unit,
    onScrollEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberNearestFirstListState(stops)
    val currentOnScrollEnd by rememberUpdatedState(onScrollEnd)
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .drop(1)
            .filterNot { it }
            .collect { currentOnScrollEnd() }
    }
    val isCityPreview = (stopsLine as? ExploreStopsLine.Stops)?.isCityPreview == true
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HelStopDimens.MinTouchTarget)
                .padding(horizontal = HelStopDimens.Space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
            ) {
                Text(
                    text = if (isCityPreview) "Stops in central Helsinki" else "Nearby stops",
                    style = MaterialTheme.typography.titleLarge,
                    color = HelStopTheme.colors.inkPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                if (stopsLine is ExploreStopsLine.Stops) StopsStatus(stopsLine)
            }
            PanelTextAction(
                text = "Close",
                onClick = onClose,
                modifier = Modifier.testTag(ExploreTestTags.CloseListButton),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag(ExploreTestTags.StopList),
        ) {
            itemsIndexed(
                items = stops,
                key = { _, stop -> stop.item.location.id },
                contentType = { _, _ -> "nearby_stop" },
            ) { index, stop ->
                StopListRow(
                    stop = stop,
                    showDistance = !isCityPreview,
                    selected = stop.item.location.id == selectedStopId,
                    showBottomDivider = index < stops.lastIndex,
                    onClick = { onSelectStop(stop.item.location.id) },
                )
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
private fun StopListRow(
    stop: ExploreStop,
    showDistance: Boolean,
    selected: Boolean,
    showBottomDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopListRow(
        title = stop.item.location.name,
        subtitle = if (showDistance) "${stop.modesText} · ${stop.distanceText}" else stop.modesText,
        maxLines = if (isLargeText()) Int.MAX_VALUE else 1,
        selected = selected,
        showBottomDivider = showBottomDivider,
        dividerStartIndent = HelStopDimens.Space16,
        contentPadding = PaddingValues(horizontal = HelStopDimens.Space16, vertical = 10.dp),
        leading = { HelStopModeBadge(mode = stop.item.location.modes.dominantTransitMode()) },
        trailing = { StopRewardBadge(stop) },
        onClick = onClick,
        modifier = modifier
            .background(if (selected) colors.actionSoft else colors.surface)
            .testTag(ExploreTestTags.nearbyStopRow(stop.item.location.id)),
    )
}

/** The XP that the stop is still worth, or a check in the color of its mode once it is discovered. */
@Composable
internal fun StopRewardBadge(
    stop: ExploreStop,
    modifier: Modifier = Modifier,
) {
    if (stop.discovered) {
        DiscoveredCheckBadge(mode = stop.item.location.modes.dominantTransitMode(), modifier = modifier)
    } else {
        HelStopXpPill(text = "+10 XP", modifier = modifier)
    }
}

@Composable
private fun DiscoveredCheckBadge(
    mode: TransitMode,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val modeColors = colors.modeColors(mode)
    Box(
        modifier = modifier
            .size(28.dp)
            .background(modeColors.fill, CircleShape)
            .border(HelStopDimens.BorderStrong, colors.borderStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = HelStopIcons.Check,
            contentDescription = "Discovered",
            modifier = Modifier.size(14.dp),
            tint = modeColors.onFill,
        )
    }
}
