package com.helstop.app.strip

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.helstop.app.R
import com.helstop.core.data.ongoing.OngoingJourneyStatus
import com.helstop.core.designsystem.HelStopBadgeSize
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIconBadge
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopRouteBadge
import com.helstop.core.designsystem.HelStopTextBadge
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.badgeCode
import com.helstop.core.model.TransitMode

private val ModeEdgeHeight = 4.5.dp

/**
 * The **Ongoing Journey** on top of the bottom bar (`DESIGN.md` §7.2), which handles the bottom inset. Its
 * content follows the state of the journey, and it scrolls when it does not fit.
 *
 * @param isOnExplore the map with the rewards and the path is right above the strip.
 */
@Composable
internal fun JourneyStrip(
    uiState: JourneyStripUiState,
    isOnExplore: Boolean,
    onEvent: (JourneyStripEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val status = uiState.status
    val needsPlayer = status is OngoingJourneyStatus.Asking || status is OngoingJourneyStatus.LocationProblem
    val scrollState = key(status::class) { rememberScrollState() }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (needsPlayer) colors.rewardSoft else colors.surface,
        contentColor = colors.inkPrimary,
    ) {
        Column {
            HorizontalDivider(thickness = HelStopDimens.BorderStrong, color = colors.borderStrong)
            if (!needsPlayer) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ModeEdgeHeight)
                        .background(status.mode?.let { colors.modeColors(it).fill } ?: colors.surfaceSubtle),
                )
                HorizontalDivider(thickness = HelStopDimens.BorderStrong, color = colors.borderStrong)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .verticalScroll(scrollState)
                    .padding(uiState.contentPadding()),
                verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            ) {
                StripHeader(uiState = uiState, onEvent = onEvent)
                // Without the key, a press that began in one state could end on a button of the next one.
                key(status::class, uiState.view) {
                    StripActions(uiState = uiState, isOnExplore = isOnExplore, onEvent = onEvent)
                }
            }
        }
    }
}

private fun JourneyStripUiState.contentPadding(): PaddingValues {
    val isOneRow = view == JourneyStripView.COLLAPSED &&
        (status is OngoingJourneyStatus.Moving || status is OngoingJourneyStatus.Checking)
    val isMoving = status is OngoingJourneyStatus.Moving && view != JourneyStripView.FINISH_WARNING
    return PaddingValues(
        start = HelStopDimens.Space16,
        end = HelStopDimens.Space16,
        top = if (isOneRow || isMoving) 10.dp else 14.dp,
        bottom = when {
            isOneRow -> 10.dp
            // "Not sure" has room of its own.
            status is OngoingJourneyStatus.Asking -> 6.dp
            else -> 14.dp
        },
    )
}

private val OngoingJourneyStatus.mode: TransitMode?
    get() = when (this) {
        is OngoingJourneyStatus.Riding -> mode
        is OngoingJourneyStatus.GotOff -> mode
        else -> null
    }

/** The same one for every state, so that TalkBack reads what has changed. */
@Composable
private fun StripHeader(
    uiState: JourneyStripUiState,
    onEvent: (JourneyStripEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = uiState.status
    val warning = uiState.finishWarning?.takeIf { uiState.view == JourneyStripView.FINISH_WARNING }
    val isMovingNormally = status is OngoingJourneyStatus.Moving && warning == null
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (warning == null) StatusBadge(status = status)
        Column(modifier = Modifier.weight(1f)) {
            if (status is OngoingJourneyStatus.Moving && warning == null) {
                StripClock(
                    startedAtEpochMillis = uiState.startedAtEpochMillis,
                    color = HelStopTheme.colors.inkMuted,
                    before = status.vehicleLabel,
                    after = status.note,
                )
            }
            StripCopy(
                title = warning?.title ?: status.title,
                text = warning?.text ?: (status as? OngoingJourneyStatus.Message)?.text,
                isLongText = warning != null || status is OngoingJourneyStatus.NothingCounted,
            )
        }
        val isPausedByProblem = status is OngoingJourneyStatus.LocationProblem ||
            (status is OngoingJourneyStatus.Asking && !status.isBeforeReveal)
        if (isPausedByProblem) {
            StripClock(
                startedAtEpochMillis = uiState.startedAtEpochMillis,
                color = HelStopTheme.colors.inkPrimary,
            )
        }
        if (isMovingNormally) ExpandButton(view = uiState.view, onEvent = onEvent)
    }
}

@Composable
private fun StripCopy(
    title: String,
    text: String?,
    isLongText: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(if (isLongText) HelStopDimens.Space4 else 0.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = colors.inkPrimary)
        if (text != null) {
            Text(
                text = text,
                style = if (isLongText) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
        }
    }
}

@Composable
private fun StatusBadge(
    status: OngoingJourneyStatus,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    when (status) {
        is OngoingJourneyStatus.Riding -> status.mode?.let {
            RideBadge(mode = it, routeName = status.route?.name, modifier = modifier)
        } ?: WaitingBadge(modifier)
        is OngoingJourneyStatus.Looking,
        OngoingJourneyStatus.Checking,
        OngoingJourneyStatus.WaitingForInternet,
        -> WaitingBadge(modifier)
        is OngoingJourneyStatus.LocationProblem -> HelStopTextBadge(
            text = "!",
            modifier = modifier,
            size = HelStopBadgeSize.LargeGlance,
            containerColor = colors.reward,
            contentColor = colors.onReward,
        )
        is OngoingJourneyStatus.GotOff -> {
            val modeColors = status.mode?.let(colors::modeColors)
            CheckBadge(
                containerColor = modeColors?.fill ?: colors.action,
                contentColor = modeColors?.onFill ?: colors.onAction,
                modifier = modifier,
            )
        }
        OngoingJourneyStatus.RewardsReady -> HelStopIconBadge(
            icon = HelStopIcons.Star,
            modifier = modifier,
            size = HelStopBadgeSize.LargeGlance,
            containerColor = colors.reward,
            contentColor = colors.onReward,
        )
        is OngoingJourneyStatus.Asking, is OngoingJourneyStatus.NothingCounted -> Unit
    }
}

/** The route, or the letter of the mode while the route is not known. */
@Composable
private fun RideBadge(
    mode: TransitMode,
    routeName: String?,
    modifier: Modifier = Modifier,
) {
    if (routeName.isNullOrBlank()) {
        val modeColors = HelStopTheme.colors.modeColors(mode)
        HelStopTextBadge(
            text = mode.badgeCode,
            modifier = modifier,
            size = HelStopBadgeSize.LargeGlance,
            containerColor = modeColors.fill,
            contentColor = modeColors.onFill,
        )
    } else {
        HelStopRouteBadge(
            mode = mode,
            routeName = routeName,
            modifier = modifier,
            size = HelStopBadgeSize.LargeGlance,
        )
    }
}

@Composable
private fun WaitingBadge(modifier: Modifier = Modifier) {
    HelStopTextBadge(text = "…", modifier = modifier, size = HelStopBadgeSize.LargeGlance)
}

@Composable
private fun CheckBadge(
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    HelStopIconBadge(
        icon = HelStopIcons.Check,
        modifier = modifier,
        size = HelStopBadgeSize.LargeGlance,
        containerColor = containerColor,
        contentColor = contentColor,
    )
}

@Composable
private fun ExpandButton(
    view: JourneyStripView,
    onEvent: (JourneyStripEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isExpanded = view == JourneyStripView.EXPANDED
    IconButton(
        onClick = { onEvent(if (isExpanded) JourneyStripEvent.Collapse else JourneyStripEvent.Expand) },
        modifier = modifier.size(HelStopDimens.MinTouchTarget),
    ) {
        Icon(
            imageVector = if (isExpanded) HelStopIcons.CaretDown else HelStopIcons.CaretUp,
            contentDescription = stringResource(if (isExpanded) R.string.strip_show_less else R.string.strip_show_more),
        )
    }
}
