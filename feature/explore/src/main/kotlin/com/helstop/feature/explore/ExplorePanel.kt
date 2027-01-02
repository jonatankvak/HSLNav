package com.helstop.feature.explore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.helstop.core.designsystem.HelStopColors
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopHairlineDivider
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopTheme
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * The **Explore Panel** (`DESIGN.md` §7.1): the Now row, one big button, and the Stops line. Opening it puts the list
 * in their place, while the button moves to the bottom and stays within reach.
 *
 * It is never higher than the height it gets. When the rows need more, for example with large text, the Now row
 * scrolls.
 */
@Composable
internal fun ExplorePanel(
    uiState: ExploreUiState,
    state: ExplorePanelState,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val animationSpec = explorePanelAnimationSpec()
    val canOpen = uiState.stops.nearby.isNotEmpty()
    val isListVisible by remember(state) { derivedStateOf { state.openFraction > 0f } }
    val nestedScroll = remember(state, animationSpec, density) {
        ExplorePanelNestedScroll(state, animationSpec, minFlingVelocityPx = with(density) { MinFlingVelocity.toPx() })
    }

    fun animateTo(value: ExplorePanelValue) {
        scope.launch { state.animateTo(value, animationSpec) }
    }

    BackHandler(enabled = state.isOpen) { animateTo(ExplorePanelValue.Collapsed) }
    PanelSnapHaptics(state)

    Layout(
        // In the order of PanelSlot.
        contents = listOf(
            {
                if (isListVisible) {
                    ExploreStopList(
                        stops = uiState.stops.nearby,
                        stopsLine = uiState.stopsLine,
                        selectedStopId = uiState.selectedStopId,
                        onClose = { animateTo(ExplorePanelValue.Collapsed) },
                        onSelectStop = { stopId ->
                            onEvent(ExploreEvent.SelectStop(stopId))
                            animateTo(ExplorePanelValue.Collapsed)
                        },
                        onScrollEnd = { scope.launch { state.settleAfterScroll(animationSpec) } },
                        // Only the list moves the panel. A Now row that is too high has to scroll itself.
                        modifier = Modifier.nestedScroll(nestedScroll),
                    )
                }
            },
            { if (isListVisible) FooterBackground() },
            {
                uiState.nowRow?.let { nowRow ->
                    ExploreNowRow(
                        row = nowRow,
                        showDistance = !uiState.isCityPreview,
                        onDeselectStop = { onEvent(ExploreEvent.SelectStop(null)) },
                        onDismissNotice = { onEvent(ExploreEvent.DismissStartNotice) },
                        modifier = Modifier
                            .scrollWhenTooHigh(content = nowRow.identity)
                            .padding(top = NowRowRoomAbove),
                    )
                }
            },
            {
                val notice = uiState.notice
                HelStopPrimaryButton(
                    text = notice?.actionLabel ?: "Start journey",
                    onClick = {
                        onEvent(notice?.action ?: ExploreEvent.StartJourney)
                        // The open list hides the Now row, which says why a journey did not start.
                        animateTo(ExplorePanelValue.Collapsed)
                    },
                    maxLines = 2,
                    isQuiet = notice?.needsPlayer == false,
                    modifier = Modifier.testTag(ExploreTestTags.MainButton),
                )
            },
            {
                ExploreStopsLine(
                    line = uiState.stopsLine,
                    onOpen = { animateTo(ExplorePanelValue.Open) },
                    onEvent = onEvent,
                )
            },
            { DragPill() },
        ),
        modifier = modifier
            .panelSurface(HelStopTheme.colors)
            .anchoredDraggable(
                state = state.draggable,
                orientation = Orientation.Vertical,
                flingBehavior = AnchoredDraggableDefaults.flingBehavior(
                    state = state.draggable,
                    animationSpec = animationSpec,
                ),
            )
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .testTag(ExploreTestTags.Panel),
        measurePolicy = remember(state, canOpen) { ExplorePanelMeasurePolicy(state, canOpen) },
    )
}

private enum class PanelSlot { List, Footer, NowRow, Button, StopsLine, DragPill }

/**
 * Places the rows for the height that the [state] has now. Only the layout reads it, so a drag does not recompose
 * anything, and the children keep their size.
 */
private class ExplorePanelMeasurePolicy(
    private val state: ExplorePanelState,
    private val canOpen: Boolean,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<List<Measurable>>,
        constraints: Constraints,
    ): MeasureResult {
        fun measureSlot(slot: PanelSlot, slotConstraints: Constraints): Placeable? =
            measurables[slot.ordinal].firstOrNull()?.measure(slotConstraints)

        val width = constraints.maxWidth
        val side = HelStopDimens.Space16.roundToPx()
        val rowConstraints = Constraints.fixedWidth((width - side * 2).coerceAtLeast(0))
        val rowsTop = RowsTop.roundToPx()
        val rowGap = HelStopDimens.Space12.roundToPx()

        val pill = measureSlot(PanelSlot.DragPill, Constraints())
        val button = checkNotNull(measureSlot(PanelSlot.Button, rowConstraints))
        val stopsLine = checkNotNull(measureSlot(PanelSlot.StopsLine, rowConstraints))
        val belowNowRow = button.height + StopsLineGap.roundToPx() + stopsLine.height + StopsLineBottom.roundToPx()
        // Without room to grow, the list could never open.
        val roomToOpen = if (canOpen) MinRoomToOpen.roundToPx() else 0
        val nowRowMaxHeight =
            (constraints.maxHeight - rowsTop - rowGap - belowNowRow - roomToOpen).coerceAtLeast(0)
        val roomAbove = NowRowRoomAbove.roundToPx()
        val nowRow = measureSlot(PanelSlot.NowRow, rowConstraints.copy(maxHeight = nowRowMaxHeight + roomAbove))

        val closedButtonY = rowsTop + if (nowRow != null) nowRow.height - roomAbove + rowGap else 0
        val collapsedHeight = closedButtonY + belowNowRow
        val openHeight = constraints.maxHeight.coerceAtLeast(collapsedHeight)
        val height = state.updateHeights(collapsedHeight, if (canOpen) openHeight else null)
        val fraction = state.openFraction

        val footerHeight = button.height + rowGap * 2
        val listTop = ListTop.roundToPx()
        val list = measureSlot(
            PanelSlot.List,
            Constraints.fixed(width, (openHeight - footerHeight - listTop).coerceAtLeast(0)),
        )
        val footer = measureSlot(PanelSlot.Footer, Constraints.fixed(width, footerHeight))
        val buttonY = lerp(closedButtonY, openHeight - rowGap - button.height, fraction)
        val closedAlpha = (1f - fraction * 3f).coerceIn(0f, 1f)
        val openAlpha = (fraction * 2f).coerceIn(0f, 1f)

        return layout(width, height) {
            if (openAlpha > 0f) {
                list?.placeWithLayer(0, listTop) { alpha = openAlpha }
                footer?.placeWithLayer(0, buttonY - rowGap) { alpha = openAlpha }
            }
            // What cannot be seen is not placed, so it gets no taps and TalkBack skips it.
            if (closedAlpha > 0f) {
                nowRow?.placeWithLayer(side, rowsTop - roomAbove) { alpha = closedAlpha }
                stopsLine.placeWithLayer(side, closedButtonY + button.height + StopsLineGap.roundToPx()) {
                    alpha = closedAlpha
                }
            }
            button.place(side, buttonY)
            pill?.place((width - pill.width) / 2, DragPillTop.roundToPx())
        }
    }
}

/** A subtle tick each time the panel opens or closes (`DESIGN.md` §6.2). */
@Composable
private fun PanelSnapHaptics(state: ExplorePanelState) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(state, haptic) {
        snapshotFlow { state.draggable.settledValue }
            .drop(1)
            .collect { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
}

@Composable
private fun DragPill(modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .size(width = 44.dp, height = 5.dp)
            .background(HelStopTheme.colors.hairline, CircleShape),
    )
}

/** Hides the end of the list behind the button. */
@Composable
private fun FooterBackground(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HelStopTheme.colors.surface),
    ) {
        HelStopHairlineDivider()
    }
}

/** Scrolls only when it does not fit. Otherwise, a drag here moves the panel. New [content] starts at its top. */
@Composable
private fun Modifier.scrollWhenTooHigh(content: Any): Modifier {
    val scrollState = key(content) { rememberScrollState() }
    val isTooHigh by remember(scrollState) { derivedStateOf { scrollState.maxValue in 1 until Int.MAX_VALUE } }
    return verticalScroll(scrollState, enabled = isTooHigh)
}

/** White with rounded top corners and an ink outline. The bottom bar draws the line below it. */
internal fun Modifier.panelSurface(colors: HelStopColors): Modifier = this
    .clip(PanelShape)
    .background(colors.surface)
    .drawWithContent {
        drawContent()
        val stroke = HelStopDimens.BorderStrong.toPx()
        val radius = HelStopDimens.RadiusSheet.toPx() - stroke / 2
        drawRoundRect(
            color = colors.borderStrong,
            topLeft = Offset(stroke / 2, stroke / 2),
            // The bottom of the outline is cut off.
            size = Size(size.width - stroke, size.height + radius * 2),
            cornerRadius = CornerRadius(radius),
            style = Stroke(stroke),
        )
    }

private val PanelShape = RoundedCornerShape(topStart = HelStopDimens.RadiusSheet, topEnd = HelStopDimens.RadiusSheet)
private val MinFlingVelocity = 125.dp
private val MinRoomToOpen = 48.dp
private val DragPillTop = 9.dp
private val RowsTop = 24.dp
private val ListTop = 15.dp
private val StopsLineGap = 4.dp
private val StopsLineBottom = 2.dp
