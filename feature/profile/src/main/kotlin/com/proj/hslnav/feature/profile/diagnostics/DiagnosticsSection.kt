package com.proj.hslnav.feature.profile.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme

/** Changing the choice takes one tap, just like giving it. */
@Composable
internal fun DiagnosticsSection(
    state: DiagnosticsUiState.Shown,
    onAnswer: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
    ) {
        Text(
            text = "Crash and problem reports",
            style = MaterialTheme.typography.titleLarge,
            color = colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        HorizontalDivider(thickness = HslNavDimens.Hairline, color = colors.hairline)
        DiagnosticsSwitch(isOn = state.isOn, onAnswer = onAnswer)
        HorizontalDivider(thickness = HslNavDimens.Hairline, color = colors.hairline)
        state.unsavedAnswer?.let { answer -> UnsavedAnswer(answer, onRetry = { onAnswer(answer) }) }
        DiagnosticsSummary(state.controller)
        state.installId?.let { id ->
            SelectionContainer {
                Text(
                    text = "ID of your reports: $id",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
        }
    }
}

/** Has its own button, because after a failed no the switch is already off. */
@Composable
private fun UnsavedAnswer(answer: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
        Text(
            text = if (answer) {
                "Your choice could not be saved, so reports stay off."
            } else {
                "Reports are off, but this could not be saved. They can turn on again when the app restarts."
            },
            style = MaterialTheme.typography.bodySmall,
            color = HslNavTheme.colors.liveOnSoft,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        HslNavSecondaryButton(text = "Try again", onClick = onRetry, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun DiagnosticsSwitch(isOn: Boolean, onAnswer: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = HslNavTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HslNavDimens.MinTouchTarget)
            .toggleable(value = isOn, role = Role.Switch, onValueChange = onAnswer)
            .padding(vertical = HslNavDimens.Space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Send reports",
            style = MaterialTheme.typography.titleMedium,
            color = colors.inkPrimary,
            modifier = Modifier
                .weight(1f)
                .padding(end = HslNavDimens.Space12),
        )
        Switch(
            checked = isOn,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAction,
                checkedTrackColor = colors.action,
                checkedBorderColor = colors.borderStrong,
                uncheckedThumbColor = colors.inkSecondary,
                uncheckedTrackColor = colors.surfaceSubtle,
                uncheckedBorderColor = colors.borderStrong,
            ),
        )
    }
}
