package com.helstop.app.strip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.helstop.app.R
import com.helstop.core.data.ongoing.LocationProblemCause
import com.helstop.core.data.ongoing.OngoingJourneyStatus
import com.helstop.core.data.ongoing.VehicleChoice
import com.helstop.core.data.ongoing.VehicleOption
import com.helstop.core.data.ongoing.VehicleQuestion
import com.helstop.core.designsystem.HelStopBadgeSize
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopRouteBadge
import com.helstop.core.designsystem.HelStopSecondaryButton
import com.helstop.core.designsystem.HelStopTheme

private const val MAX_FONT_SCALE_SIDE_BY_SIDE = 1.3f

/** Large text wraps inside a button instead of being cut off. */
private const val MAX_BUTTON_LINES = 3

/** Everything below the header. Nothing for a state in which the player can only wait. */
@Composable
internal fun StripActions(
    uiState: JourneyStripUiState,
    isOnExplore: Boolean,
    onEvent: (JourneyStripEvent) -> Unit,
) {
    when (val status = uiState.status) {
        is OngoingJourneyStatus.Moving -> when (uiState.view) {
            JourneyStripView.COLLAPSED -> Unit
            JourneyStripView.EXPANDED -> ExpandedRide(status = status, onFinish = { onEvent(JourneyStripEvent.Finish) })
            JourneyStripView.FINISH_WARNING -> StripButtons {
                SecondaryAction(
                    text = stringResource(R.string.strip_finish_anyway),
                    onClick = { onEvent(JourneyStripEvent.FinishAnyway) },
                    isDestructive = true,
                )
                PrimaryAction(
                    text = stringResource(R.string.strip_keep_riding),
                    onClick = { onEvent(JourneyStripEvent.Collapse) },
                )
            }
        }

        is OngoingJourneyStatus.GotOff -> PrimaryAction(
            text = stringResource(R.string.strip_finish_and_see_rewards),
            onClick = { onEvent(JourneyStripEvent.Finish) },
        )

        is OngoingJourneyStatus.Asking ->
            // Without the key, a press that began on one ride would answer for the next one.
            key(status.question.rideStartedAtEpochMillis) {
                QuestionChoices(
                    question = status.question,
                    onAnswer = { choice -> onEvent(JourneyStripEvent.Answer(status.question, choice)) },
                )
            }

        is OngoingJourneyStatus.LocationProblem -> LocationActions(cause = status.cause, onEvent = onEvent)

        OngoingJourneyStatus.RewardsReady -> PrimaryAction(
            text = stringResource(R.string.strip_see_rewards),
            onClick = { onEvent(JourneyStripEvent.OpenExplore) },
        )

        is OngoingJourneyStatus.NothingCounted -> if (isOnExplore) {
            PrimaryAction(
                text = stringResource(R.string.strip_back_to_map),
                onClick = { onEvent(JourneyStripEvent.Dismiss) },
            )
        } else {
            PrimaryAction(
                text = stringResource(R.string.strip_see_why),
                onClick = { onEvent(JourneyStripEvent.OpenExplore) },
            )
        }

        OngoingJourneyStatus.Checking, OngoingJourneyStatus.WaitingForInternet -> Unit
    }
}

/** Finish stays, because location may not come back. */
@Composable
private fun LocationActions(
    cause: LocationProblemCause,
    onEvent: (JourneyStripEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (label, wayOut) = when (cause) {
        LocationProblemCause.TURNED_OFF -> R.string.strip_turn_on to JourneyStripEvent.TurnOnLocation
        LocationProblemCause.NOT_ALLOWED -> R.string.strip_allow_location to JourneyStripEvent.AllowPreciseLocation
        LocationProblemCause.APPROXIMATE_ONLY ->
            R.string.strip_allow_precise_location to JourneyStripEvent.AllowPreciseLocation
    }
    StripButtons(modifier = modifier) {
        SecondaryAction(
            text = stringResource(R.string.finish_journey),
            onClick = { onEvent(JourneyStripEvent.Finish) },
        )
        PrimaryAction(text = stringResource(label), onClick = { onEvent(wayOut) })
    }
}

@Composable
private fun ExpandedRide(
    status: OngoingJourneyStatus.Moving,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
        if (status is OngoingJourneyStatus.Riding) StopLine(riding = status)
        SecondaryAction(text = stringResource(R.string.strip_finish_journey), onClick = onFinish)
    }
}

@Composable
private fun QuestionChoices(
    question: VehicleQuestion,
    onAnswer: (VehicleChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = question.choices()
    val areShort = options.size == 2 && options.all { it.route != null && it.stops == null }
    Column(modifier = modifier) {
        StripButtons(mayShareRow = areShort, gap = if (areShort) 10.dp else HelStopDimens.Space8) {
            options.forEach { option ->
                // Without the key, a press that began on one choice would answer with the one that takes its place.
                key(option.id) {
                    ChoiceButton(option = option, isShort = areShort, onClick = { onAnswer(option.choice) })
                }
            }
        }
        TextButton(
            onClick = { onAnswer(VehicleChoice.NotSure) },
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = HelStopDimens.Space4)
                .heightIn(min = HelStopDimens.MinTouchTarget),
            colors = ButtonDefaults.textButtonColors(contentColor = HelStopTheme.colors.inkPrimary),
        ) {
            Text(
                text = stringResource(R.string.vehicle_question_not_sure),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

/** @param isShort the route badge fits beside its name, which is all there is to say. */
@Composable
private fun ChoiceButton(
    option: VehicleOption,
    isShort: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopSecondaryButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (isShort) 56.dp else 52.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = HelStopDimens.Space8),
    ) {
        val route = option.route
        if (isShort && route != null) {
            HelStopRouteBadge(
                mode = route.mode,
                routeName = route.name,
                modifier = Modifier.padding(end = HelStopDimens.Space8),
                size = HelStopBadgeSize.MediumGlance,
            )
            Text(text = option.routes, style = MaterialTheme.typography.labelLarge, color = colors.inkPrimary)
        } else {
            // The end of a long label is what tells the choices apart, so it goes to the next line.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = option.routes, style = MaterialTheme.typography.labelLarge, color = colors.inkPrimary)
                option.stops?.let { stops ->
                    Text(text = stops, style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
                }
            }
        }
    }
}

@Composable
private fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HelStopPrimaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        maxLines = MAX_BUTTON_LINES,
    )
}

@Composable
private fun SecondaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDestructive: Boolean = false,
) {
    HelStopSecondaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        maxLines = MAX_BUTTON_LINES,
        isDestructive = isDestructive,
    )
}

/**
 * Two buttons of equal size side by side when both labels fit on one line, and otherwise one below the other.
 *
 * @param mayShareRow false to stack them anyway.
 */
@Composable
private fun StripButtons(
    modifier: Modifier = Modifier,
    mayShareRow: Boolean = true,
    gap: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    val isSmallEnough = mayShareRow && LocalDensity.current.fontScale <= MAX_FONT_SCALE_SIDE_BY_SIDE
    Layout(content = content, modifier = modifier.fillMaxWidth()) { buttons, constraints ->
        val gapPx = gap.roundToPx()
        val width = constraints.maxWidth
        val halfWidth = (width - gapPx) / 2
        val isSideBySide = isSmallEnough &&
            buttons.size == 2 &&
            buttons.all { it.maxIntrinsicWidth(Constraints.Infinity) <= halfWidth }
        val placeables = buttons.map { it.measure(Constraints.fixedWidth(if (isSideBySide) halfWidth else width)) }
        val height = if (isSideBySide) {
            placeables.maxOf { it.height }
        } else {
            placeables.sumOf { it.height } + gapPx * (placeables.size - 1)
        }
        layout(width, height) {
            var x = 0
            var y = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(x, y)
                if (isSideBySide) x += halfWidth + gapPx else y += placeable.height + gapPx
            }
        }
    }
}
