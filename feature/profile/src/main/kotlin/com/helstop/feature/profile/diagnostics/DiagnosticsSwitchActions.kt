package com.helstop.feature.profile.diagnostics

import androidx.compose.runtime.Immutable

/**
 * What the switch can do. There is no way to turn reports on, only to ask: the player has to read
 * what they agree to first (`docs/privacy/diagnostics.md`).
 *
 * @property onRetryAnswer saves the last answer again, after that failed.
 */
@Immutable
internal class DiagnosticsSwitchActions(
    val onAsk: () -> Unit,
    val onTurnOff: () -> Unit,
    val onRetryAnswer: () -> Unit,
)
