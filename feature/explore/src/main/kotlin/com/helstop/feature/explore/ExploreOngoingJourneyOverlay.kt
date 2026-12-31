package com.helstop.feature.explore

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.PlayerLocationStatus
import com.helstop.core.data.ongoing.VehicleChoice
import com.helstop.core.data.ongoing.VehicleQuestion
import com.helstop.core.data.ongoing.currentMode
import com.helstop.core.data.ongoing.droppedRideNotes
import com.helstop.core.data.ongoing.formatOngoingElapsed
import com.helstop.core.data.ongoing.statusCopy
import com.helstop.core.designsystem.HelStopButtonVariant
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopMapIconButton
import com.helstop.core.designsystem.HelStopMapOverlayPill
import com.helstop.core.designsystem.HelStopModePill
import com.helstop.core.designsystem.HelStopMotion
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopSecondaryButton
import com.helstop.core.designsystem.HelStopSurfaceCard
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.rememberReducedMotionEnabled
import kotlinx.coroutines.delay

private const val TIMER_TICK_MILLIS = 1_000L

@Composable
internal fun ExploreOngoingJourneyOverlay(
    journey: OngoingJourney,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(horizontal = HelStopDimens.Space16)
            .padding(bottom = HelStopDimens.Space12),
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
    ) {
        HelStopMapIconButton(
            icon = HelStopIcons.Recenter,
            contentDescription = "Recenter map",
            onClick = { onEvent(ExploreEvent.RecenterMap) },
            modifier = Modifier
                .align(Alignment.End)
                .testTag(ExploreTestTags.RecenterButton),
        )

        val phase = journey.phase
        val activeQuestion = journey.activeQuestion
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
        ) {
            if (activeQuestion != null) {
                // Without the key, a press that began on one ride would answer for the next one.
                key(activeQuestion.rideStartedAtEpochMillis) {
                    VehicleQuestionBanner(
                        question = activeQuestion,
                        isBeforeReveal = phase is OngoingJourneyPhase.Asking,
                        onAnswer = { choice ->
                            onEvent(ExploreEvent.AnswerVehicleQuestion(activeQuestion, choice))
                        },
                    )
                }
            }

            when (phase) {
                is OngoingJourneyPhase.Tracking -> LiveTransitPassCard(
                    journey = journey,
                    onEvent = onEvent,
                )

                is OngoingJourneyPhase.Verifying -> VerifyingJourneyCard(
                    journey = journey,
                    finishedAtEpochMillis = phase.finishedAtEpochMillis,
                )

                is OngoingJourneyPhase.Ended.NothingVerified -> EndedNoRidesCard(
                    reasons = remember(phase) { phase.droppedRideNotes },
                )

                // The question above is all there is to do.
                is OngoingJourneyPhase.Asking -> Unit

                // Its Reward Reveal opens by itself.
                is OngoingJourneyPhase.Ended.Accepted -> Unit
            }
        }

        when (phase) {
            is OngoingJourneyPhase.Tracking -> HelStopPrimaryButton(
                text = "Finish journey",
                onClick = { onEvent(ExploreEvent.FinishJourney) },
                variant = HelStopButtonVariant.Live,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.FinishJourneyButton),
            )

            is OngoingJourneyPhase.Ended.NothingVerified -> HelStopPrimaryButton(
                text = "Back to map",
                onClick = { onEvent(ExploreEvent.DismissEndedJourney) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.DismissEndedJourneyButton),
            )

            is OngoingJourneyPhase.Settling, is OngoingJourneyPhase.Ended.Accepted -> Unit
        }
    }
}

@Composable
private fun LiveTransitPassCard(
    journey: OngoingJourney,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val status = remember(journey) { journey.statusCopy() }

    HelStopSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.OngoingJourneyCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(HelStopDimens.Space16),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LivePill(label = "LIVE", pulsing = true)
            journey.currentMode?.let { HelStopModePill(mode = it) }
        }
        Spacer(modifier = Modifier.height(HelStopDimens.Space12))
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            OngoingElapsedTimer(startedAtEpochMillis = journey.startedAtEpochMillis)
            Text(
                text = "Elapsed time",
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
            )
        }
        Spacer(modifier = Modifier.height(HelStopDimens.Space12))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space4),
        ) {
            Text(
                text = status.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            status.subtitle?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
        }
        when (journey.location) {
            PlayerLocationStatus.PERMISSION_REQUIRED,
            PlayerLocationStatus.APPROXIMATE_ONLY,
            -> {
                Spacer(modifier = Modifier.height(HelStopDimens.Space12))
                HelStopSecondaryButton(
                    text = "Allow precise location",
                    onClick = { onEvent(ExploreEvent.AllowPreciseLocation) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            PlayerLocationStatus.TURNED_OFF -> {
                Spacer(modifier = Modifier.height(HelStopDimens.Space12))
                HelStopSecondaryButton(
                    text = "Turn on location",
                    onClick = { onEvent(ExploreEvent.TurnOnLocation) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            PlayerLocationStatus.LOCATING,
            PlayerLocationStatus.AVAILABLE,
            -> Unit
        }
    }
}

/**
 * Live Coral status pill (`DESIGN.md` §2.4 & §7.2). Respects Reduced Motion and defers infinite
 * animation reads to `graphicsLayer` so the pill avoids per-frame recomposition.
 */
@Composable
private fun LivePill(
    label: String,
    pulsing: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val dotAlphaState: State<Float> = if (pulsing && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "LiveDotPulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = HelStopMotion.LivePulseDurationMs,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "LiveDotAlpha",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }

    HelStopMapOverlayPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = label
        },
        floatingOverMap = false,
        containerColor = colors.liveSoft,
        contentColor = colors.liveOnSoft,
        borderColor = colors.live,
        contentPadding = PaddingValues(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
    ) {
        Box(
            modifier = Modifier.size(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { alpha = dotAlphaState.value * 0.3f }
                    .clip(CircleShape)
                    .background(colors.live),
            )
            Box(
                modifier = Modifier
                    .size(HelStopDimens.LiveDotSize)
                    .graphicsLayer { alpha = dotAlphaState.value }
                    .clip(CircleShape)
                    .background(colors.live),
            )
        }
        HelStopTabularText(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.liveOnSoft,
            maxLines = 1,
        )
    }
}

@Composable
private fun VerifyingJourneyCard(
    journey: OngoingJourney,
    finishedAtEpochMillis: Long,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val status = remember(journey) { journey.statusCopy() }
    HelStopSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.OngoingJourneyCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(HelStopDimens.Space16),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LivePill(label = "CHECKING", pulsing = false)
            ElapsedTimeText(
                elapsedMillis = finishedAtEpochMillis - journey.startedAtEpochMillis,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(modifier = Modifier.height(HelStopDimens.Space12))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space4),
        ) {
            Text(
                text = status.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
            status.subtitle?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
        }
    }
}

@Composable
private fun VehicleQuestionBanner(
    question: VehicleQuestion,
    isBeforeReveal: Boolean,
    onAnswer: (VehicleChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.VehicleQuestionBanner),
        floatingOverMap = true,
        containerColor = colors.rewardSoft,
        borderColor = colors.borderStrong,
        contentPadding = PaddingValues(HelStopDimens.Space16),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8)) {
            Text(
                text = if (isBeforeReveal) "Before your reveal" else "Quick check",
                style = MaterialTheme.typography.labelMedium,
                color = colors.rewardOnSoft,
            )
            Text(
                text = question.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
            Text(
                text = "Your choice makes sure the right stops count.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
            question.choices().forEach { option ->
                // Without the key, a press that began on one choice would answer with the one that takes its place.
                key(option.id) {
                    HelStopPrimaryButton(
                        text = option.label,
                        onClick = { onAnswer(option.choice) },
                        modifier = Modifier.fillMaxWidth(),
                        // The end of a long label is what tells the choices apart. The banner scrolls.
                        maxLines = Int.MAX_VALUE,
                    )
                }
            }
            HelStopSecondaryButton(
                text = "Not sure",
                onClick = { onAnswer(VehicleChoice.NotSure) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.VehicleQuestionNotSureButton),
            )
        }
    }
}

@Composable
private fun EndedNoRidesCard(
    reasons: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.OngoingEndedSummaryCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(HelStopDimens.Space16),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8)) {
            Text(
                text = "No rides verified",
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
            if (reasons.isEmpty()) {
                Text(
                    text = "No HSL transit ride was detected during this journey.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                )
            } else {
                reasons.forEach { reason ->
                    Text(
                        text = "• $reason",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                    )
                }
            }
            Text(
                text = "Your recorded path is shown on the map. Nothing was saved to journey history.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }
    }
}

@Composable
private fun OngoingElapsedTimer(
    startedAtEpochMillis: Long,
    modifier: Modifier = Modifier,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(TIMER_TICK_MILLIS)
        }
    }
    ElapsedTimeText(
        elapsedMillis = nowMillis - startedAtEpochMillis,
        style = MaterialTheme.typography.displaySmall,
        modifier = modifier,
    )
}

@Composable
private fun ElapsedTimeText(
    elapsedMillis: Long,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    HelStopTabularText(
        text = formatOngoingElapsed(elapsedMillis),
        style = style,
        color = HelStopTheme.colors.inkPrimary,
        modifier = modifier,
    )
}
