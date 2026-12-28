package com.proj.hslnav.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.data.recording.FieldRecorderStatus
import com.proj.hslnav.core.designsystem.HslNavConfirmationDialog
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TransitDataFreshness

/** The fade ends a little below the status bar. */
private const val STATUS_BAR_PROTECTION_RATIO = 1.2f

@Composable
internal fun ProfileRoute(
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resetFailed by viewModel.resetFailed.collectAsStateWithLifecycle()
    val isResetting by viewModel.isResetting.collectAsStateWithLifecycle()
    val dataFreshness by viewModel.dataFreshness.collectAsStateWithLifecycle()
    val fieldRecorderStatus by viewModel.fieldRecorderStatus.collectAsStateWithLifecycle()
    val isDeletingRecordings by viewModel.isDeletingRecordings.collectAsStateWithLifecycle()
    val deleteRecordingsFailed by viewModel.deleteRecordingsFailed.collectAsStateWithLifecycle()
    ProfileScreen(
        uiState = uiState,
        resetFailed = resetFailed,
        isResetting = isResetting,
        onRetry = viewModel::onRetry,
        onResetProgress = viewModel::onResetProgress,
        modifier = modifier,
        dataFreshness = dataFreshness,
        fieldRecorderStatus = fieldRecorderStatus,
        isDeletingRecordings = isDeletingRecordings,
        deleteRecordingsFailed = deleteRecordingsFailed,
        onToggleFieldRecording = viewModel::onToggleFieldRecording,
        onDeleteRecordings = viewModel::onDeleteRecordings,
    )
}

@Composable
internal fun ProfileScreen(
    uiState: ProfileUiState,
    resetFailed: Boolean,
    onResetProgress: () -> Unit,
    modifier: Modifier = Modifier,
    isResetting: Boolean = false,
    onRetry: () -> Unit = {},
    dataFreshness: TransitDataFreshness? = null,
    onOpenUrl: ((String) -> Boolean)? = null,
    fieldRecorderStatus: FieldRecorderStatus? = null,
    isDeletingRecordings: Boolean = false,
    deleteRecordingsFailed: Boolean = false,
    onToggleFieldRecording: (Boolean) -> Unit = {},
    onDeleteRecordings: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HslNavTheme.colors.canvas)
            .statusBarProtection(HslNavTheme.colors.canvas)
            .verticalScroll(rememberScrollState())
            // After verticalScroll, so that the content scrolls behind the status bar. The bottom bar
            // below this screen already covers the bottom inset.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(HslNavDimens.Space20),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space24),
    ) {
        Text(
            text = "Profile",
            style = MaterialTheme.typography.headlineSmall,
            color = HslNavTheme.colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        when (uiState) {
            ProfileUiState.Loading -> Message("Loading your progress…")
            ProfileUiState.Error -> ProfileError(onRetry = onRetry)
            is ProfileUiState.Content -> ProgressSections(uiState.progression)
        }
        DataAttributionSection(
            dataFreshness = dataFreshness,
            onOpenUrl = onOpenUrl,
        )
        if (fieldRecorderStatus != null) {
            FieldRecordingSection(
                status = fieldRecorderStatus,
                isDeleting = isDeletingRecordings,
                deleteFailed = deleteRecordingsFailed,
                onToggle = onToggleFieldRecording,
                onDeleteRecordings = onDeleteRecordings,
            )
        }
        if (uiState is ProfileUiState.Content && uiState.progression.journeysCount > 0) {
            ResetProgress(
                resetFailed = resetFailed,
                isResetting = isResetting,
                onResetProgress = onResetProgress,
            )
        }
    }
}

/** Fades out what scrolls behind the status bar, so that the clock and icons stay readable. */
@Composable
private fun Modifier.statusBarProtection(color: Color): Modifier {
    val statusBars = WindowInsets.statusBars
    return drawWithContent {
        drawContent()
        val height = statusBars.getTop(this) * STATUS_BAR_PROTECTION_RATIO
        if (height > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to color,
                    1f / STATUS_BAR_PROTECTION_RATIO to color.copy(alpha = 0.8f),
                    1f to Color.Transparent,
                    endY = height,
                ),
                size = size.copy(height = height),
            )
        }
    }
}

@Composable
private fun ProfileError(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
        Message("Your progress could not be loaded. Please try again.")
        HslNavSecondaryButton(
            text = "Retry",
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ProgressSections(progression: PlayerProgression, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space24)) {
        LevelCard(progression.level)
        if (progression.journeysCount == 0) {
            Message("Accept your first journey to start discovering stops, Territories, and Achievements.")
        }
        DiscoverySummary(progression)
        ModeBreakdown(progression.modeProgress)
        Territories(progression.territoryProgress)
        Achievements(progression.achievements)
    }
}

@Composable
private fun ResetProgress(
    resetFailed: Boolean,
    isResetting: Boolean,
    onResetProgress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isConfirming by rememberSaveable { mutableStateOf(false) }
    if (isConfirming) {
        HslNavConfirmationDialog(
            title = "Reset all progress?",
            text = "This deletes every journey, discovery, and Achievement, and all your XP. It cannot be undone.",
            confirmLabel = "Delete everything",
            dismissLabel = "Keep my progress",
            onConfirm = {
                isConfirming = false
                onResetProgress()
            },
            onDismiss = { isConfirming = false },
        )
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
        if (resetFailed) {
            Text(
                text = "Your progress could not be reset. Please try again.",
                style = MaterialTheme.typography.bodySmall,
                color = HslNavTheme.colors.liveOnSoft,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        HslNavSecondaryButton(
            text = if (isResetting) "Resetting…" else "Reset all progress",
            onClick = { isConfirming = true },
            enabled = !isResetting,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = HslNavTheme.colors.inkSecondary,
        modifier = modifier,
    )
}
