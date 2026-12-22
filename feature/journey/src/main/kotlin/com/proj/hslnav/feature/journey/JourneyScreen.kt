package com.proj.hslnav.feature.journey

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.designsystem.HslNavButtonVariant
import com.proj.hslnav.core.designsystem.HslNavCheckbox
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavLiveRecordingPill
import com.proj.hslnav.core.designsystem.HslNavMotion
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.rememberReducedMotionEnabled

@Composable
internal fun JourneyRoute(
    onDiscard: () -> Unit,
    onShowReveal: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnShowReveal by rememberUpdatedState(onShowReveal)
    LaunchedEffect(uiState.acceptedJourneyId) {
        uiState.acceptedJourneyId?.let { currentOnShowReveal(it) }
    }

    if (uiState.isFinished) {
        JourneyReviewScreen(
            uiState = uiState,
            onStopKeptChange = viewModel::onStopKeptChange,
            onAccept = viewModel::onAccept,
            onDiscard = onDiscard,
            modifier = modifier,
        )
    } else {
        JourneyInProgressScreen(
            uiState = uiState,
            onFinishNow = viewModel::onFinishNow,
            modifier = modifier,
        )
    }
}

@Composable
internal fun JourneyInProgressScreen(
    uiState: JourneyUiState,
    onFinishNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val journey = uiState.simulatedJourney
    val pathFraction by animateFloatAsState(
        targetValue = uiState.pathIndex.toFloat() / journey.path.lastIndex,
        animationSpec = if (reducedMotion) snap() else tween(PathPointIntervalMillis.toInt(), easing = LinearEasing),
        label = "JourneyPathFraction",
    )

    JourneyScreenLayout(
        modifier = modifier,
        footer = {
            HslNavPrimaryButton(
                text = "Finish now",
                onClick = onFinishNow,
                variant = HslNavButtonVariant.Live,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        JourneyScreenHeader(title = journey.title, subtitle = "Journey in progress")
        HslNavSurfaceCard(modifier = Modifier.fillMaxWidth(), floatingOverMap = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HslNavLiveRecordingPill(elapsedText = "Simulated")
                TransitModePill(mode = journey.mode)
            }
            Spacer(modifier = Modifier.height(HslNavDimens.Space16))
            HslNavTabularText(
                text = formatElapsed(uiState.elapsedMillis),
                style = MaterialTheme.typography.displaySmall,
                color = HslNavTheme.colors.inkPrimary,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(modifier = Modifier.height(HslNavDimens.Space16))
            LatestStop(
                stopName = uiState.detectedStops.last().location.name,
                stopCount = uiState.detectedStops.size,
                reducedMotion = reducedMotion,
            )
        }
        JourneyPathMap(
            path = journey.path,
            stops = uiState.detectedStops.map { JourneyMapStop(it.location.position, journey.mode) },
            pathFraction = { pathFraction },
            showPosition = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LatestStop(
    stopName: String,
    stopCount: Int,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        HslNavTabularText(
            text = if (stopCount == 1) "1 stop detected" else "$stopCount stops detected",
            style = MaterialTheme.typography.labelMedium,
            color = HslNavTheme.colors.inkSecondary,
        )
        AnimatedContent(
            targetState = stopName,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn() + scaleIn(HslNavMotion.chipPopSpring(), initialScale = 0.8f) togetherWith fadeOut()
                }
            },
            label = "LatestStop",
        ) { name ->
            Text(
                text = name,
                style = MaterialTheme.typography.titleLarge,
                color = HslNavTheme.colors.inkPrimary,
            )
        }
    }
}

@Composable
internal fun JourneyReviewScreen(
    uiState: JourneyUiState,
    onStopKeptChange: (stopId: String, isKept: Boolean) -> Unit,
    onAccept: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val journey = uiState.simulatedJourney
    var isConfirmingDiscard by rememberSaveable { mutableStateOf(false) }
    // Leaving while the save is running would hide whether the journey was kept.
    BackHandler { isConfirmingDiscard = !uiState.isSaving }
    if (isConfirmingDiscard) {
        DiscardJourneyDialog(
            onDiscard = {
                isConfirmingDiscard = false
                onDiscard()
            },
            onKeepReviewing = { isConfirmingDiscard = false },
        )
    }

    JourneyScreenLayout(
        modifier = modifier,
        footer = {
            val message = when {
                uiState.saveFailed -> "Your journey could not be saved. Please try again."
                uiState.keptStops.isEmpty() -> "Keep at least one stop to accept this journey."
                else -> null
            }
            if (message != null) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = HslNavTheme.colors.liveOnSoft,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            HslNavPrimaryButton(
                text = if (uiState.isSaving) "Saving…" else "Accept journey",
                onClick = onAccept,
                enabled = uiState.keptStops.isNotEmpty() && !uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            HslNavSecondaryButton(
                text = "Discard",
                onClick = { isConfirmingDiscard = true },
                enabled = !uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        JourneyScreenHeader(
            title = "Review journey",
            subtitle = "Untick any stop you did not visit. You cannot change a journey after accepting it.",
        )
        JourneyPathMap(
            path = journey.path.take(uiState.pathIndex + 1),
            stops = uiState.detectedStops.map { stop ->
                JourneyMapStop(
                    position = stop.location.position,
                    mode = journey.mode,
                    isKept = stop.location.id !in uiState.deselectedStopIds,
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Column {
            uiState.detectedStops.forEach { stop ->
                val isKept = stop.location.id !in uiState.deselectedStopIds
                HslNavListRow(
                    title = stop.location.name,
                    subtitle = journey.mode.displayLabel(),
                    muted = !isKept,
                    showBottomDivider = true,
                    trailing = { HslNavCheckbox(checked = isKept, onCheckedChange = null) },
                    modifier = Modifier.toggleable(
                        value = isKept,
                        enabled = !uiState.isSaving,
                        role = Role.Checkbox,
                        onValueChange = { onStopKeptChange(stop.location.id, it) },
                    ),
                )
            }
        }
    }
}

@Composable
private fun DiscardJourneyDialog(
    onDiscard: () -> Unit,
    onKeepReviewing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    AlertDialog(
        onDismissRequest = onKeepReviewing,
        title = { Text("Discard this journey?") },
        text = { Text("Its stops will not be added to your map.") },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
                HslNavPrimaryButton(
                    text = "Keep reviewing",
                    onClick = onKeepReviewing,
                    modifier = Modifier.fillMaxWidth(),
                )
                HslNavSecondaryButton(
                    text = "Discard journey",
                    onClick = onDiscard,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        containerColor = colors.surface,
        titleContentColor = colors.inkPrimary,
        textContentColor = colors.inkSecondary,
        modifier = modifier.border(HslNavDimens.BorderStrong, colors.borderStrong, AlertDialogDefaults.shape),
    )
}

private fun formatElapsed(elapsedMillis: Long): String {
    val seconds = elapsedMillis / 1_000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
