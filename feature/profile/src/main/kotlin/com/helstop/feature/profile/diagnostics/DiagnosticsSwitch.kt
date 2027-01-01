package com.helstop.feature.profile.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopSecondaryButton
import com.helstop.core.designsystem.HelStopSwitchRow
import com.helstop.core.designsystem.HelStopTheme

@Composable
internal fun DiagnosticsSwitch(
    state: DiagnosticsUiState.Shown,
    actions: DiagnosticsSwitchActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        HelStopSwitchRow(
            title = "Send crash and problem reports",
            checked = state.isOn,
            onCheckedChange = { isOn -> if (isOn) actions.onAsk() else actions.onTurnOff() },
        )
        state.unsavedAnswer?.let { answer -> UnsavedAnswer(answer, onRetry = actions.onRetryAnswer) }
    }
}

/** Has its own button, because after a failed no the switch is already off. */
@Composable
private fun UnsavedAnswer(answer: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(vertical = HelStopDimens.Space12),
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
    ) {
        Text(
            text = if (answer) {
                "Your choice wasn't saved, so reports stay off."
            } else {
                "Reports are off, but this wasn't saved. They can turn on again when the app restarts."
            },
            style = MaterialTheme.typography.bodySmall,
            color = HelStopTheme.colors.liveOnSoft,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        HelStopSecondaryButton(text = "Try again", onClick = onRetry, modifier = Modifier.fillMaxWidth())
    }
}
