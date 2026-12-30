package com.proj.hslnav.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.PlayerLocationStatus
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.currentMode
import com.proj.hslnav.core.data.ongoing.explanationText
import com.proj.hslnav.core.data.ongoing.formatOngoingElapsed
import com.proj.hslnav.core.data.ongoing.optionLabel
import com.proj.hslnav.core.data.ongoing.optionsToShow
import com.proj.hslnav.core.data.ongoing.promptTitle
import com.proj.hslnav.core.data.ongoing.statusCopy
import com.proj.hslnav.core.designsystem.HslNavButtonVariant
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavLivePill
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavRecenterFab
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.delay

private const val TIMER_TICK_MILLIS = 1_000L

@Composable
internal fun ExploreOngoingJourneyOverlay(
    journey: OngoingJourney,
    onRecenterMap: () -> Unit,
    onFinishJourney: () -> Unit,
    onAnswerQuestion: (VehicleQuestion, List<LiveVehicleId>) -> Unit,
    onDismissEndedJourney: () -> Unit,
    onAllowPreciseLocation: () -> Unit,
    onTurnOnLocation: () -> Unit,
    modifier: Modifier = Modifier,
    canMarkProblem: Boolean = false,
    onMarkProblem: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .padding(horizontal = HslNavDimens.Space16)
            .padding(bottom = HslNavDimens.Space12),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canMarkProblem) {
                MarkProblemPill(onClick = onMarkProblem)
            }
            HslNavRecenterFab(
                onClick = onRecenterMap,
                modifier = Modifier.testTag(ExploreTestTags.RecenterButton),
            )
        }

        val activeQuestion = journey.activeQuestion
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
        ) {
            if (activeQuestion != null) {
                // Without the key, a press that began on one ride would answer for the next one.
                key(activeQuestion.rideStartedAtEpochMillis) {
                    VehicleQuestionBanner(
                        question = activeQuestion,
                        isBeforeReveal = journey.phase == OngoingJourneyPhase.ASKING,
                        onAnswer = { vehicleIds -> onAnswerQuestion(activeQuestion, vehicleIds) },
                    )
                }
            }

            when (journey.phase) {
                OngoingJourneyPhase.TRACKING -> LiveTransitPassCard(
                    journey = journey,
                    onAllowPreciseLocation = onAllowPreciseLocation,
                    onTurnOnLocation = onTurnOnLocation,
                )

                OngoingJourneyPhase.VERIFYING -> VerifyingJourneyCard(journey = journey)

                OngoingJourneyPhase.ASKING -> {
                    if (activeQuestion == null) {
                        VerifyingJourneyCard(journey = journey)
                    }
                }

                OngoingJourneyPhase.ENDED -> {
                    if (journey.acceptedJourneyId == null) {
                        EndedNoRidesCard(journey = journey)
                    }
                }
            }
        }

        when (journey.phase) {
            OngoingJourneyPhase.TRACKING -> HslNavPrimaryButton(
                text = "Finish journey",
                onClick = onFinishJourney,
                variant = HslNavButtonVariant.Live,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.FinishJourneyButton),
            )

            OngoingJourneyPhase.ENDED -> if (journey.acceptedJourneyId == null) {
                HslNavPrimaryButton(
                    text = "Back to map",
                    onClick = onDismissEndedJourney,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(ExploreTestTags.DismissEndedJourneyButton),
                )
            }

            OngoingJourneyPhase.VERIFYING, OngoingJourneyPhase.ASKING -> Unit
        }
    }
}

@Composable
private fun LiveTransitPassCard(
    journey: OngoingJourney,
    onAllowPreciseLocation: () -> Unit,
    onTurnOnLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val status = remember(journey) { journey.statusCopy() }

    HslNavSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.OngoingJourneyCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(HslNavDimens.Space16),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HslNavLivePill(label = "LIVE", pulsing = true, floatingOverMap = false)
            journey.currentMode?.let { OngoingModePill(mode = it) }
        }
        Spacer(modifier = Modifier.height(HslNavDimens.Space12))
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            OngoingElapsedTimer(
                startedAtEpochMillis = journey.startedAtEpochMillis,
                finishedAtEpochMillis = journey.finishedAtEpochMillis,
            )
            Text(
                text = "Elapsed time",
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
            )
        }
        Spacer(modifier = Modifier.height(HslNavDimens.Space12))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4),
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
                Spacer(modifier = Modifier.height(HslNavDimens.Space12))
                HslNavSecondaryButton(
                    text = "Allow precise location",
                    onClick = onAllowPreciseLocation,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            PlayerLocationStatus.TURNED_OFF -> {
                Spacer(modifier = Modifier.height(HslNavDimens.Space12))
                HslNavSecondaryButton(
                    text = "Turn on location",
                    onClick = onTurnOnLocation,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            PlayerLocationStatus.LOCATING,
            PlayerLocationStatus.AVAILABLE,
            -> Unit
        }
    }
}

@Composable
private fun VerifyingJourneyCard(
    journey: OngoingJourney,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val status = remember(journey) { journey.statusCopy() }
    HslNavSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.OngoingJourneyCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(HslNavDimens.Space16),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HslNavLivePill(label = "CHECKING", pulsing = false, floatingOverMap = false)
            OngoingElapsedTimer(
                startedAtEpochMillis = journey.startedAtEpochMillis,
                finishedAtEpochMillis = journey.finishedAtEpochMillis,
                compact = true,
            )
        }
        Spacer(modifier = Modifier.height(HslNavDimens.Space12))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4),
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
    onAnswer: (List<LiveVehicleId>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.VehicleQuestionBanner),
        floatingOverMap = true,
        containerColor = colors.rewardSoft,
        borderColor = colors.borderStrong,
        contentPadding = PaddingValues(HslNavDimens.Space16),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
            Text(
                text = if (isBeforeReveal) "Before your reveal" else "Quick check",
                style = MaterialTheme.typography.labelMedium,
                color = colors.rewardOnSoft,
            )
            Text(
                text = question.promptTitle(),
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
            Text(
                text = "Your choice makes sure the right stops count.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
            question.optionsToShow().forEach { option ->
                val vehicleIds = question.vehicleIdsOf(option)
                // Without the key, a press that began on one choice would answer with the one that takes its place.
                key(vehicleIds.toSet()) {
                    HslNavPrimaryButton(
                        text = question.optionLabel(option),
                        onClick = { onAnswer(vehicleIds) },
                        modifier = Modifier.fillMaxWidth(),
                        // The end of a long label is what tells the choices apart. The banner scrolls.
                        maxLines = Int.MAX_VALUE,
                    )
                }
            }
            HslNavSecondaryButton(
                text = "Not sure",
                onClick = { onAnswer(emptyList()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.VehicleQuestionNotSureButton),
            )
        }
    }
}

@Composable
private fun EndedNoRidesCard(
    journey: OngoingJourney,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val reasons = remember(journey.rejected) {
        journey.rejected.map { it.explanationText() }.distinct()
    }
    HslNavSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.OngoingEndedSummaryCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(HslNavDimens.Space16),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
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
    finishedAtEpochMillis: Long?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    var nowMillis by remember(startedAtEpochMillis, finishedAtEpochMillis) {
        mutableLongStateOf(finishedAtEpochMillis ?: System.currentTimeMillis())
    }
    LaunchedEffect(startedAtEpochMillis, finishedAtEpochMillis) {
        if (finishedAtEpochMillis != null) {
            nowMillis = finishedAtEpochMillis
            return@LaunchedEffect
        }
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(TIMER_TICK_MILLIS)
        }
    }
    val elapsedText = formatOngoingElapsed((finishedAtEpochMillis ?: nowMillis) - startedAtEpochMillis)
    HslNavTabularText(
        text = elapsedText,
        style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.displaySmall,
        color = HslNavTheme.colors.inkPrimary,
        modifier = modifier,
    )
}

@Composable
private fun OngoingModePill(
    mode: TransitMode,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val modeColors = colors.modeColors(mode.toModeTone())
    val shape = RoundedCornerShape(HslNavDimens.RadiusPill)
    Text(
        text = mode.displayLabel(),
        style = MaterialTheme.typography.labelMedium,
        color = modeColors.onFill,
        modifier = modifier
            .clip(shape)
            .background(modeColors.fill)
            .border(HslNavDimens.BorderStrong, colors.borderStrong, shape)
            .padding(horizontal = HslNavDimens.Space12, vertical = 4.dp),
    )
}
