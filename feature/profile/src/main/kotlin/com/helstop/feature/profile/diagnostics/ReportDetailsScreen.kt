package com.helstop.feature.profile.diagnostics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.feature.profile.ProfilePage

@Composable
internal fun ReportDetailsRoute(
    viewModel: DiagnosticsViewModel,
    onAsk: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ReportDetailsScreen(
        uiState = uiState,
        actions = viewModel.switchActions(onAsk),
        onBack = onBack,
        modifier = modifier,
    )
}

/** What the reports contain, in the same words as the question. */
@Composable
internal fun ReportDetailsScreen(
    uiState: DiagnosticsUiState,
    actions: DiagnosticsSwitchActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ProfilePage(title = "Problem reports", onBack = onBack, modifier = modifier) {
        if (uiState is DiagnosticsUiState.Shown) {
            DiagnosticsSwitch(state = uiState, actions = actions)
            Spacer(modifier = Modifier.height(HelStopDimens.Space12))
            DiagnosticsSummary(uiState.controller)
            Spacer(modifier = Modifier.height(HelStopDimens.Space12))
            PrivacyNoticeButton(controller = uiState.controller, modifier = Modifier.fillMaxWidth())
            uiState.installId?.let { id ->
                Spacer(modifier = Modifier.height(HelStopDimens.Space12))
                ReportId(id)
            }
        }
    }
}

/** The player needs the ID to get a copy of their reports or to have them deleted. */
@Composable
private fun ReportId(id: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = "ID of your reports",
            style = MaterialTheme.typography.bodySmall,
            color = HelStopTheme.colors.inkSecondary,
        )
        SelectionContainer {
            Text(
                text = id,
                style = MaterialTheme.typography.titleSmall,
                color = HelStopTheme.colors.inkPrimary,
            )
        }
    }
}
