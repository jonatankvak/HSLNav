package com.helstop.feature.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.helstop.core.designsystem.HelStopConfirmationDialog
import com.helstop.core.designsystem.HelStopSettingRow
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.TransitDataFreshness
import com.helstop.feature.profile.diagnostics.DiagnosticsSwitch
import com.helstop.feature.profile.diagnostics.DiagnosticsSwitchActions
import com.helstop.feature.profile.diagnostics.DiagnosticsUiState
import java.time.ZoneId

/**
 * The rows about the app itself. They do not wait for the player's progress, so that reports can
 * always be turned off.
 *
 * @param progression what a reset would delete, or null while that is not known.
 */
@Composable
internal fun AppSection(
    progression: PlayerProgression?,
    dataFreshness: TransitDataFreshness?,
    diagnostics: DiagnosticsUiState,
    diagnosticsActions: DiagnosticsSwitchActions,
    isResetting: Boolean,
    resetFailed: Boolean,
    onOpenReportDetails: () -> Unit,
    onOpenDataCredits: () -> Unit,
    onResetProgress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = "App",
            style = MaterialTheme.typography.titleLarge,
            color = HelStopTheme.colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        if (diagnostics is DiagnosticsUiState.Shown) {
            DiagnosticsSwitch(state = diagnostics, actions = diagnosticsActions)
            HelStopSettingRow(title = "What the reports contain", onClick = onOpenReportDetails)
        }
        DataCreditsRow(dataFreshness = dataFreshness, onClick = onOpenDataCredits)
        if (progression != null && progression.journeysCount > 0) {
            ResetRow(
                progression = progression,
                isResetting = isResetting,
                resetFailed = resetFailed,
                onResetProgress = onResetProgress,
            )
        }
    }
}

@Composable
private fun DataCreditsRow(
    dataFreshness: TransitDataFreshness?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalLocale.current.platformLocale
    val zoneId = ZoneId.systemDefault()
    // The app can stay on Profile overnight, and then "today" has to become a date.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        onPauseOrDispose {}
    }
    val subtitle = remember(dataFreshness, now, zoneId, locale) {
        dataFreshness?.let { stopsDateSummary(it, now, zoneId, locale) }
    }
    HelStopSettingRow(title = DATA_CREDITS_TITLE, onClick = onClick, modifier = modifier, subtitle = subtitle)
}

@Composable
private fun ResetRow(
    progression: PlayerProgression,
    isResetting: Boolean,
    resetFailed: Boolean,
    onResetProgress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isConfirming by rememberSaveable { mutableStateOf(false) }
    if (isConfirming) {
        HelStopConfirmationDialog(
            title = "Reset all progress?",
            text = resetWarning(progression),
            confirmLabel = "Delete everything",
            dismissLabel = "Keep my progress",
            onConfirm = {
                isConfirming = false
                onResetProgress()
            },
            onDismiss = { isConfirming = false },
        )
    }
    HelStopSettingRow(
        title = if (isResetting) "Resetting…" else "Reset all progress",
        onClick = { isConfirming = true },
        modifier = modifier,
        subtitle = if (resetFailed) "Nothing was deleted. Please try again." else null,
        isError = resetFailed,
        enabled = !isResetting,
    )
}

internal fun resetWarning(progression: PlayerProgression): String {
    val journeys = counted(progression.journeysCount, "journey")
    val stops = counted(progression.discoveredLocationCount, "stop")
    return "You will lose $journeys, $stops, and ${progression.totalXp} XP. This cannot be undone."
}

private fun counted(count: Int, noun: String) = if (count == 1) "1 $noun" else "$count ${noun}s"
