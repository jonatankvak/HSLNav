package com.helstop.feature.explore

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helstop.core.designsystem.HelStopBadgeSize
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopHairlineDivider
import com.helstop.core.designsystem.HelStopIconBadge
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopMotion
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopSecondaryButton
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.designsystem.SpaceGroteskFontFamily
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.designsystem.rememberIsLoadingSlow

/**
 * The **Reward Panel** (`DESIGN.md` §7.3): takes the place of the Journey Strip and Explore Panel
 * on Explore after an accepted journey. Capped at 60% of the screen, with Header and Done pinned
 * while longer reward lists scroll between them.
 */
@Composable
internal fun ExploreRewardPanel(
    rewards: ExploreRewardsUiState,
    choreography: ExploreRewardChoreography?,
    onDone: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (rewards) {
        is ExploreRewardsUiState.Loading -> {
            // Shown only after 300ms so a fast read never flashes a loading state.
            if (rememberIsLoadingSlow()) {
                RewardPanelContainer(
                    modifier = modifier.testTag(ExploreTestTags.RewardPanel),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = HelStopDimens.Space16,
                                top = PanelTopPadding,
                                end = HelStopDimens.Space16,
                                bottom = HelStopDimens.Space16,
                            ),
                        verticalArrangement = Arrangement.spacedBy(HeaderToDoneGap),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExploreSpinner(size = LoadingSpinnerSize)
                            Text(
                                text = "Adding up your journey…",
                                style = MaterialTheme.typography.titleLarge,
                                color = HelStopTheme.colors.inkPrimary,
                            )
                        }
                        DoneButton(onDone = onDone)
                    }
                }
            }
        }

        is ExploreRewardsUiState.Error -> {
            RewardPanelContainer(
                modifier = modifier.testTag(ExploreTestTags.RewardPanel),
            ) {
                ErrorRewardPanelContent(onRetry = onRetry, onDone = onDone)
            }
        }

        is ExploreRewardsUiState.Ready -> {
            val active = checkNotNull(choreography)
            val skipModifier = if (active.isFinished) {
                Modifier
            } else {
                Modifier.pointerInput(rewards.journeyId) {
                    detectTapGestures { active.skip() }
                }
            }
            Box(
                modifier = modifier
                    .graphicsLayer {
                        val slide = active.panelSlideFraction
                        translationY = (1f - slide) * size.height
                    },
            ) {
                RewardPanelContainer(
                    modifier = skipModifier.testTag(ExploreTestTags.RewardPanel),
                ) {
                    ReadyRewardPanelContent(
                        rewards = rewards,
                        choreography = active,
                        onDone = onDone,
                    )
                }
                if (active.showConfetti) {
                    RewardConfettiBurst(modifier = Modifier.matchParentSize())
                }
            }
        }
    }
}

@Composable
private fun RewardPanelContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .panelSurface(HelStopTheme.colors)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
    ) {
        content()
    }
}

@Composable
private fun ErrorRewardPanelContent(
    onRetry: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val isTextLarge = isLargeText()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(
                start = HelStopDimens.Space16,
                top = PanelTopPadding,
                end = HelStopDimens.Space16,
                bottom = HelStopDimens.Space16,
            ),
        verticalArrangement = Arrangement.spacedBy(HeaderToDoneGap),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isTextLarge) {
                HelStopIconBadge(
                    icon = HelStopIcons.Alert,
                    size = HelStopBadgeSize.Panel,
                    containerColor = colors.surfaceSubtle,
                    contentColor = colors.inkPrimary,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = "Your journey is saved",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "We couldn't show what you earned. The stops and XP are already yours.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
        }
        ErrorActions(onRetry = onRetry, onDone = onDone)
    }
}

/** Side-by-side equal buttons when they fit on one line, stacked on large text or narrow screens. */
@Composable
private fun ErrorActions(
    onRetry: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSmallEnough = !isLargeText()
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            HelStopSecondaryButton(
                text = "Try again",
                onClick = onRetry,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.RewardRetryButton),
            )
            HelStopPrimaryButton(
                text = "Done",
                onClick = onDone,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.RewardDoneButton),
            )
        },
    ) { measurables, constraints ->
        val gapPx = ErrorActionsGap.roundToPx()
        val width = constraints.maxWidth
        val halfWidth = ((width - gapPx) / 2).coerceAtLeast(0)
        val isSideBySide = isSmallEnough &&
            measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= halfWidth }
        val placeables = measurables.map {
            it.measure(Constraints.fixedWidth(if (isSideBySide) halfWidth else width))
        }
        val height = if (isSideBySide) {
            placeables.maxOf { it.height }
        } else {
            placeables.sumOf { it.height } + gapPx
        }
        layout(width, height) {
            if (isSideBySide) {
                placeables[0].placeRelative(0, 0)
                placeables[1].placeRelative(halfWidth + gapPx, 0)
            } else {
                placeables[0].placeRelative(0, 0)
                placeables[1].placeRelative(0, placeables[0].height + gapPx)
            }
        }
    }
}

private class RowMetricsSnapshot(val tops: IntArray, val heights: IntArray)

@Stable
private class RewardRowMetrics {
    /** Read only inside [RewardPanelMeasurePolicy.measure] so geometry changes never trigger recomposition. */
    var snapshot by mutableStateOf(RowMetricsSnapshot(IntArray(0), IntArray(0)))
        private set

    fun update(newTops: IntArray, newHeights: IntArray) {
        val current = snapshot
        if (!current.tops.contentEquals(newTops) || !current.heights.contentEquals(newHeights)) {
            snapshot = RowMetricsSnapshot(newTops, newHeights)
        }
    }
}

@Composable
private fun ReadyRewardPanelContent(
    rewards: ExploreRewardsUiState.Ready,
    choreography: ExploreRewardChoreography,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasRows = rewards.rows.isNotEmpty()
    val scrollState = rememberScrollState()
    val rowMetrics = remember(rewards.journeyId) { RewardRowMetrics() }

    Layout(
        contents = listOf(
            {
                RewardHeader(
                    title = rewards.title,
                    subtitle = rewards.subtitle,
                    displayedXp = choreography.displayedRewardXp,
                )
            },
            {
                if (hasRows) {
                    Layout(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .verticalScroll(scrollState)
                            .testTag(ExploreTestTags.RewardRowsList),
                        content = {
                            rewards.rows.forEach { row ->
                                val isRevealed = if (row.isTerritoryRow) {
                                    choreography.showTerritories
                                } else {
                                    choreography.showUnlocks
                                }
                                AnimatedRewardRow(
                                    row = row,
                                    isRevealed = isRevealed,
                                    isFinished = choreography.isFinished,
                                )
                            }
                        },
                    ) { measurables, constraints ->
                        val rowConstraints = Constraints.fixedWidth(constraints.maxWidth)
                        val placeables = measurables.map { it.measure(rowConstraints) }
                        val tops = IntArray(placeables.size)
                        val heights = IntArray(placeables.size)
                        var y = 0
                        placeables.forEachIndexed { index, placeable ->
                            tops[index] = y
                            heights[index] = placeable.height
                            y += placeable.height
                        }
                        rowMetrics.update(tops, heights)
                        layout(constraints.maxWidth, y) {
                            placeables.forEachIndexed { index, placeable ->
                                placeable.placeRelative(0, tops[index])
                            }
                        }
                    }
                }
            },
            { DoneButton(onDone = onDone) },
        ),
        modifier = modifier.fillMaxWidth(),
        measurePolicy = remember(hasRows, rowMetrics) {
            RewardPanelMeasurePolicy(
                hasRows = hasRows,
                rowMetrics = rowMetrics,
            )
        },
    )
}

private enum class RewardSlot { Header, Rows, Footer }

/**
 * Pins the header and Done button while the reward rows scroll between them when they exceed the
 * 60% panel height cap. When scrolling is needed, trims the viewport slightly if the bottom-most
 * visible row would look almost complete or barely peeking, so it is clearly cut in half to signal
 * that there is more (`DESIGN.md` §7.3).
 */
private class RewardPanelMeasurePolicy(
    private val hasRows: Boolean,
    private val rowMetrics: RewardRowMetrics,
) : MultiContentMeasurePolicy {
    override fun androidx.compose.ui.layout.MeasureScope.measure(
        measurables: List<List<androidx.compose.ui.layout.Measurable>>,
        constraints: Constraints,
    ): androidx.compose.ui.layout.MeasureResult {
        val width = constraints.maxWidth
        val side = HelStopDimens.Space16.roundToPx()
        val topPad = PanelTopPadding.roundToPx()
        val bottomPad = HelStopDimens.Space16.roundToPx()
        val contentWidth = (width - side * 2).coerceAtLeast(0)
        val slotConstraints = Constraints.fixedWidth(contentWidth)

        val header = measurables[RewardSlot.Header.ordinal].first().measure(slotConstraints)
        val footer = measurables[RewardSlot.Footer.ordinal].first().measure(slotConstraints)

        val headerToRowsGap = if (hasRows) HeaderToRowsGap.roundToPx() else 0
        val rowsToFooterGap = if (hasRows) RowsToDoneGap.roundToPx() else HeaderToDoneGap.roundToPx()
        val chromeHeight = topPad + header.height + headerToRowsGap + rowsToFooterGap + footer.height + bottomPad
        val maxRowsHeight = (constraints.maxHeight - chromeHeight).coerceAtLeast(0)

        val metrics = rowMetrics.snapshot
        val rowTops = metrics.tops
        val rowHeights = metrics.heights

        val rowsMeasurable = measurables[RewardSlot.Rows.ordinal].firstOrNull()
        val rowsPlaceable = if (rowsMeasurable != null && maxRowsHeight > 0) {
            val naturalHeight = rowHeights.indices
                .lastOrNull { rowHeights[it] > 0 }
                ?.let { rowTops[it] + rowHeights[it] }
                ?: maxRowsHeight
            val viewportHeight = computeScrollViewportHeight(
                naturalHeight = naturalHeight,
                maxRowsHeight = maxRowsHeight,
                rowTops = rowTops,
                rowHeights = rowHeights,
            )
            rowsMeasurable.measure(
                Constraints(
                    minWidth = contentWidth,
                    maxWidth = contentWidth,
                    minHeight = 0,
                    maxHeight = viewportHeight,
                ),
            )
        } else {
            null
        }

        val rowsHeight = rowsPlaceable?.height ?: 0
        val totalHeight = (chromeHeight + rowsHeight).coerceAtMost(constraints.maxHeight)

        return layout(width, totalHeight) {
            header.placeRelative(side, topPad)
            val rowsY = topPad + header.height + headerToRowsGap
            rowsPlaceable?.placeRelative(side, rowsY)
            val footerY = (totalHeight - bottomPad - footer.height).coerceAtLeast(rowsY + rowsHeight)
            footer.placeRelative(side, footerY)
        }
    }
}

/**
 * Keeps the full [naturalHeight] when everything fits. When the list overflows [maxRowsHeight],
 * ensures the last visible row is cut near its middle (~50%) instead of landing flush on a row
 * boundary so the player immediately sees there is more below (`DESIGN.md` §7.3).
 */
internal fun computeScrollViewportHeight(
    naturalHeight: Int,
    maxRowsHeight: Int,
    rowTops: IntArray,
    rowHeights: IntArray,
): Int {
    val lastIndex = rowHeights.indices.lastOrNull { rowHeights[it] > 0 && rowTops[it] < maxRowsHeight } ?: -1
    return when {
        naturalHeight <= maxRowsHeight -> naturalHeight
        lastIndex < 0 -> maxRowsHeight
        else -> {
            val rowTop = rowTops[lastIndex]
            val rowHeight = rowHeights[lastIndex]
            val visibleFraction = (maxRowsHeight - rowTop).toFloat() / rowHeight.toFloat()
            when {
                // Barely peeking: pull back to cut the previous row cleanly in half when one exists.
                visibleFraction < 0.25f && lastIndex > 0 ->
                    (rowTops[lastIndex - 1] + rowHeights[lastIndex - 1] / 2).coerceIn(1, maxRowsHeight)
                // Almost complete (would look like the end of the list): trim to half of this row.
                visibleFraction > 0.75f ->
                    (rowTop + rowHeight / 2).coerceIn(1, maxRowsHeight)
                else -> maxRowsHeight
            }
        }
    }
}

@Composable
private fun RewardHeader(
    title: String,
    subtitle: String,
    displayedXp: Int,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val isTextLarge = isLargeText()
    if (isTextLarge) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.inkPrimary,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
            HelStopTabularText(
                text = "+$displayedXp XP",
                style = MaterialTheme.typography.displaySmall,
                color = colors.inkPrimary,
                modifier = Modifier.testTag(ExploreTestTags.RewardHeaderXp),
            )
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.inkPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .semantics(mergeDescendants = true) { contentDescription = "+$displayedXp XP" }
                    .testTag(ExploreTestTags.RewardHeaderXp),
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space4),
                verticalAlignment = Alignment.Bottom,
            ) {
                HelStopTabularText(
                    text = "+$displayedXp",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.inkPrimary,
                    maxLines = 1,
                )
                Text(
                    text = "XP",
                    style = HeaderXpUnitStyle,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun AnimatedRewardRow(
    row: ExploreRewardRow,
    isRevealed: Boolean,
    isFinished: Boolean,
    modifier: Modifier = Modifier,
) {
    val isTerritory = row.isTerritoryRow
    val animationSpec = if (isTerritory) {
        HelStopMotion.snappyTransitionSpring<Float>()
    } else {
        spring(dampingRatio = 0.45f)
    }
    val progress by animateFloatAsState(
        targetValue = if (isRevealed) 1f else 0f,
        animationSpec = if (isFinished) tween(0) else animationSpec,
        label = "RewardRowReveal",
    )
    val slideOffsetPx = with(LocalDensity.current) { 18.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isRevealed) Modifier else Modifier.clearAndSetSemantics {})
            .graphicsLayer {
                val effective = if (isFinished) 1f else progress
                alpha = effective.coerceIn(0f, 1f)
                if (isTerritory) {
                    translationY = (1f - effective) * slideOffsetPx
                } else {
                    val scale = StampInitialScale + (1f - StampInitialScale) * effective
                    scaleX = scale
                    scaleY = scale
                }
            },
    ) {
        HelStopHairlineDivider()
        RewardRowContent(row = row)
    }
}

@Composable
private fun RewardRowContent(
    row: ExploreRewardRow,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val isTextLarge = isLargeText()
    val rowSemantics = Modifier.semantics(mergeDescendants = true) {}

    if (isTextLarge) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .then(rowSemantics)
                .padding(top = HelStopDimens.Space12, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
            )
            Text(
                text = row.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
            row.xp?.let { xp ->
                Spacer(modifier = Modifier.height(HelStopDimens.Space4))
                HelStopXpPill(text = "+$xp XP")
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .then(rowSemantics)
                .padding(vertical = RowVerticalPadding),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (icon, containerColor, contentColor) = when (row.kind) {
                ExploreRewardRowKind.TERRITORY_EXPLORED -> Triple(HelStopIcons.Flag, colors.reward, colors.onReward)
                ExploreRewardRowKind.TERRITORY_CLAIMED -> Triple(HelStopIcons.Crown, colors.reward, colors.onReward)
                ExploreRewardRowKind.ACHIEVEMENT -> Triple(HelStopIcons.Star, colors.reward, colors.onReward)
                ExploreRewardRowKind.CHALLENGE -> Triple(HelStopIcons.Achieved, colors.action, colors.onAction)
                ExploreRewardRowKind.DROPPED_RIDE -> Triple(HelStopIcons.Minus, colors.surfaceSubtle, colors.inkPrimary)
            }
            HelStopIconBadge(
                icon = icon,
                size = HelStopBadgeSize.Panel,
                containerColor = containerColor,
                contentColor = contentColor,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary,
                )
                Text(
                    text = row.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
            row.xp?.let { xp -> HelStopXpPill(text = "+$xp XP") }
        }
    }
}

@Composable
private fun DoneButton(onDone: () -> Unit, modifier: Modifier = Modifier) {
    HelStopPrimaryButton(
        text = "Done",
        onClick = onDone,
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.RewardDoneButton),
    )
}

private const val StampInitialScale = 1.6f

private val PanelTopPadding = 18.dp
private val HeaderToDoneGap = 14.dp
private val HeaderToRowsGap = 10.dp
private val RowsToDoneGap = 8.dp
private val RowVerticalPadding = 9.dp
private val LoadingSpinnerSize = 28.dp
private val ErrorActionsGap: Dp = 10.dp

private val HeaderXpUnitStyle = androidx.compose.ui.text.TextStyle(
    fontFamily = SpaceGroteskFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 17.sp,
    lineHeight = 22.sp,
)
