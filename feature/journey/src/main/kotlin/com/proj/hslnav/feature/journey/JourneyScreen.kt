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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.proj.hslnav.core.designsystem.HslNavConfirmationDialog
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavLivePill
import com.proj.hslnav.core.designsystem.HslNavMotion
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.rememberReducedMotionEnabled

@Composable
internal fun JourneyRoute(
    simulatedJourneyId: String,
    onDiscard: () -> Unit,
    onShowReveal: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyViewModel =
        hiltViewModel<JourneyViewModel, JourneyViewModel.Factory> { it.create(simulatedJourneyId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnShowReveal by rememberUpdatedState(onShowReveal)
    LaunchedEffect(uiState.acceptedJourneyId) {
        uiState.acceptedJourneyId?.let { currentOnShowReveal(it) }
    }

    when {
        // Only for the few milliseconds it takes to read the bundled journey.
        uiState.isLoading -> JourneyScreenLayout(modifier = modifier) {}
        uiState.isJourneyUnavailable -> JourneyUnavailableScreen(
            onBack = onDiscard,
            modifier = modifier,
        )
        uiState.isFinished -> JourneyReviewScreen(
            uiState = uiState,
            onStopKeptChange = viewModel::onStopKeptChange,
            onAccept = viewModel::onAccept,
            onDiscard = onDiscard,
            modifier = modifier,
        )
        else -> JourneyInProgressScreen(
            uiState = uiState,
            onFinishNow = viewModel::onFinishNow,
            modifier = modifier,
        )
    }
}

@Composable
private fun JourneyUnavailableScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    JourneyScreenLayout(
        modifier = modifier,
        footer = {
            HslNavPrimaryButton(
                text = "Choose another journey",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        JourneyScreenHeader(
            title = "Journey unavailable",
            subtitle = "This simulated journey could not be found. Pick another route to continue.",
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
    val targetFraction = if (journey.path.size > 1) {
        (uiState.pathIndex.toFloat() / journey.path.lastIndex).coerceIn(0f, 1f)
    } else {
        1f
    }
    val pathFractionState = animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (reducedMotion) snap() else tween(PathPointIntervalMillis.toInt(), easing = LinearEasing),
        label = "JourneyPathFraction",
    )
    val mapStops = remember(uiState.detectedStops, journey.mode) {
        uiState.detectedStops.map { JourneyMapStop(it.location.position, journey.mode) }
    }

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
                HslNavLivePill(elapsedText = "Simulated")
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
                stopName = uiState.detectedStops.lastOrNull()?.location?.name ?: "Starting journey…",
                stopCount = uiState.detectedStops.size,
                reducedMotion = reducedMotion,
            )
        }
        JourneyPathMap(
            path = journey.path,
            stops = mapStops,
            pathFraction = { pathFractionState.value },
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
        HslNavConfirmationDialog(
            title = "Discard this journey?",
            text = "Its stops will not be added to your map.",
            confirmLabel = "Discard journey",
            dismissLabel = "Keep reviewing",
            onConfirm = {
                isConfirmingDiscard = false
                onDiscard()
            },
            onDismiss = { isConfirmingDiscard = false },
        )
    }
    val recordedPath = remember(journey.path, uiState.pathIndex) {
        journey.path.take(uiState.pathIndex + 1)
    }
    val reviewStops = remember(uiState.detectedStops, journey.mode, uiState.deselectedStopIds) {
        uiState.detectedStops.map { stop ->
            JourneyMapStop(
                position = stop.location.position,
                mode = journey.mode,
                isKept = stop.location.id !in uiState.deselectedStopIds,
            )
        }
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
            path = recordedPath,
            stops = reviewStops,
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

private fun formatElapsed(elapsedMillis: Long): String {
    val seconds = elapsedMillis / 1_000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
