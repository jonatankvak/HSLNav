package com.helstop.feature.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.designsystem.compactLabel
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.model.TransitMode

/** The last line of the **Explore Panel**: the stops in the list, or why there are none. */
@Immutable
sealed interface ExploreStopsLine {
    data object Loading : ExploreStopsLine

    /** There is a list to open. */
    data class Stops(
        val count: Int,
        val newCount: Int,
        val freshness: StopsFreshness,
        val isCityPreview: Boolean,
    ) : ExploreStopsLine {
        val title: String
            get() {
                val stops = if (count == 1) "1 stop" else "$count stops"
                return if (isCityPreview) "$stops in central Helsinki" else "$stops nearby"
            }

        /** Null when there is nothing to say about the stops. */
        val statusText: String?
            get() = when (freshness) {
                StopsFreshness.CURRENT -> if (newCount > 0 && !isCityPreview) "$newCount new" else null
                StopsFreshness.OFFLINE -> "Offline"
                StopsFreshness.STILL_OFFLINE -> "Still offline"
            }

        val refreshLabel: String?
            get() = when (freshness) {
                StopsFreshness.CURRENT -> null
                StopsFreshness.OFFLINE -> "Refresh"
                StopsFreshness.STILL_OFFLINE -> "Try again"
            }
    }

    data class Problem(
        val title: String,
        val text: String,
        val solution: Solution,
    ) : ExploreStopsLine

    enum class Solution { TRY_AGAIN, SHOW_ALL_MODES }
}

internal fun NearbyTransitUiState.toStopsLine(
    stops: List<ExploreStop>,
    modeFilter: TransitMode?,
    isCityPreview: Boolean,
): ExploreStopsLine = when (this) {
    NearbyTransitUiState.Loading -> ExploreStopsLine.Loading

    is NearbyTransitUiState.Error -> ExploreStopsLine.Problem(
        title = "Can't load stops",
        text = if (isInternetProblem) "Check your internet connection." else "Something went wrong on our side.",
        solution = ExploreStopsLine.Solution.TRY_AGAIN,
    )

    NearbyTransitUiState.Empty -> ExploreStopsLine.Problem(
        title = "No stops nearby",
        text = "There are no HSL stops close to you.",
        solution = ExploreStopsLine.Solution.TRY_AGAIN,
    )

    is NearbyTransitUiState.Content -> if (stops.isEmpty() && modeFilter != null) {
        ExploreStopsLine.Problem(
            title = "No ${modeFilter.compactLabel.lowercase()} stops nearby",
            text = "Other stops are close by.",
            solution = ExploreStopsLine.Solution.SHOW_ALL_MODES,
        )
    } else {
        ExploreStopsLine.Stops(
            count = stops.size,
            newCount = stops.count { !it.discovered },
            freshness = freshness,
            isCityPreview = isCityPreview,
        )
    }
}

@Composable
internal fun ExploreStopsLine(
    line: ExploreStopsLine,
    onOpen: () -> Unit,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (line) {
        ExploreStopsLine.Loading -> LoadingLine(modifier = modifier.testTag(ExploreTestTags.LoadingStatus))

        is ExploreStopsLine.Stops -> OpenListLine(
            line = line,
            onOpen = onOpen,
            onRefresh = { onEvent(ExploreEvent.Retry) },
            modifier = modifier.testTag(ExploreTestTags.StopsLine),
        )

        is ExploreStopsLine.Problem -> ProblemLine(
            problem = line,
            onEvent = onEvent,
            modifier = modifier.testTag(ExploreTestTags.StopsProblem),
        )
    }
}

@Composable
private fun OpenListLine(
    line: ExploreStopsLine.Stops,
    onOpen: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTextLarge = isLargeText()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Show the list", role = Role.Button, onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HelStopDimens.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
            ) {
                HelStopTabularText(
                    text = line.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = HelStopTheme.colors.inkPrimary,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!isTextLarge) StopsStatus(line)
            }
            if (!isTextLarge) RefreshAction(line = line, onRefresh = onRefresh)
            Icon(
                imageVector = HelStopIcons.CaretUp,
                contentDescription = null,
                tint = HelStopTheme.colors.inkPrimary,
                modifier = Modifier
                    .padding(start = HelStopDimens.Space8)
                    .size(HelStopDimens.Space24),
            )
        }
        if (isTextLarge && line.statusText != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (line.refreshLabel == null) HelStopDimens.Space12 else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StopsStatus(line = line, modifier = Modifier.weight(1f))
                RefreshAction(line = line, onRefresh = onRefresh)
            }
        }
    }
}

/** *7 new*, or *Offline* in its place. */
@Composable
internal fun StopsStatus(
    line: ExploreStopsLine.Stops,
    modifier: Modifier = Modifier,
) {
    val text = line.statusText ?: return
    val isOffline = line.freshness != StopsFreshness.CURRENT
    if (isOffline || isLargeText()) {
        HelStopTabularText(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = HelStopTheme.colors.inkSecondary,
            modifier = modifier.semantics { if (isOffline) liveRegion = LiveRegionMode.Polite },
        )
    } else {
        HelStopXpPill(text = text, soft = true, modifier = modifier)
    }
}

@Composable
private fun RefreshAction(
    line: ExploreStopsLine.Stops,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    line.refreshLabel?.let { label ->
        PanelTextAction(text = label, onClick = onRefresh, modifier = modifier.testTag(ExploreTestTags.RetryButton))
    }
}

@Composable
private fun LoadingLine(modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HelStopDimens.MinTouchTarget)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
    ) {
        ExploreSpinner(size = 20.dp)
        Text(
            text = "Loading stops…",
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkPrimary,
        )
    }
}

@Composable
internal fun ExploreSpinner(size: Dp, modifier: Modifier = Modifier) {
    CircularProgressIndicator(
        modifier = modifier.size(size),
        strokeWidth = size / 8,
        color = HelStopTheme.colors.action,
        trackColor = HelStopTheme.colors.hairline,
    )
}

@Composable
private fun ProblemLine(
    problem: ExploreStopsLine.Problem,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTextLarge = isLargeText()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HelStopDimens.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = HelStopDimens.Space4)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    text = problem.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = HelStopTheme.colors.inkPrimary,
                )
                Text(
                    text = problem.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = HelStopTheme.colors.inkSecondary,
                )
            }
            if (!isTextLarge) SolutionAction(solution = problem.solution, onEvent = onEvent)
        }
        if (isTextLarge) {
            SolutionAction(
                solution = problem.solution,
                onEvent = onEvent,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

@Composable
private fun SolutionAction(
    solution: ExploreStopsLine.Solution,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (solution) {
        ExploreStopsLine.Solution.TRY_AGAIN -> PanelTextAction(
            text = "Try again",
            onClick = { onEvent(ExploreEvent.Retry) },
            modifier = modifier.testTag(ExploreTestTags.RetryButton),
        )

        ExploreStopsLine.Solution.SHOW_ALL_MODES -> PanelTextAction(
            text = "Show all",
            onClick = { onEvent(ExploreEvent.SelectModeFilter(null)) },
            modifier = modifier.testTag(ExploreTestTags.ClearFilterButton),
        )
    }
}

/** Ends at its right edge, in line with the rest of the panel. */
@Composable
internal fun PanelTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = HelStopDimens.MinTouchTarget, minHeight = HelStopDimens.MinTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = HelStopDimens.Space8),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = HelStopTheme.colors.actionOnSoft,
        )
    }
}
