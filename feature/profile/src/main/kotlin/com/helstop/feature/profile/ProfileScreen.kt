package com.helstop.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.statusBarProtection
import com.helstop.core.model.PlayerProgression
import com.helstop.feature.profile.diagnostics.DiagnosticsViewModel

@Composable
internal fun ProfileRoute(
    viewModel: ProfileViewModel,
    diagnosticsViewModel: DiagnosticsViewModel,
    onAskAboutReports: () -> Unit,
    onOpenReportDetails: () -> Unit,
    onOpenDataCredits: () -> Unit,
    onGoToExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resetFailed by viewModel.resetFailed.collectAsStateWithLifecycle()
    val isResetting by viewModel.isResetting.collectAsStateWithLifecycle()
    val dataFreshness by viewModel.dataFreshness.collectAsStateWithLifecycle()
    val diagnosticsState by diagnosticsViewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(
        uiState = uiState,
        onRetry = viewModel::onRetry,
        onGoToExplore = onGoToExplore,
        modifier = modifier,
    ) {
        AppSection(
            progression = (uiState as? ProfileUiState.Content)?.progression,
            dataFreshness = dataFreshness,
            diagnostics = diagnosticsState,
            diagnosticsActions = diagnosticsViewModel.switchActions(onAskAboutReports),
            isResetting = isResetting,
            resetFailed = resetFailed,
            onOpenReportDetails = onOpenReportDetails,
            onOpenDataCredits = onOpenDataCredits,
            onResetProgress = viewModel::onResetProgress,
        )
    }
}

/** @param appSection shown in every state, below the player's progress. */
@Composable
internal fun ProfileScreen(
    uiState: ProfileUiState,
    onRetry: () -> Unit,
    onGoToExplore: () -> Unit,
    modifier: Modifier = Modifier,
    appSection: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HelStopTheme.colors.canvas)
            .statusBarProtection(HelStopTheme.colors.canvas)
            .verticalScroll(rememberScrollState())
            // After verticalScroll, so that the content scrolls behind the status bar. The bottom bar
            // below this screen already covers the bottom inset.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(HelStopDimens.Space20),
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space24),
    ) {
        Text(
            text = "Profile",
            style = MaterialTheme.typography.headlineSmall,
            color = HelStopTheme.colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        when (uiState) {
            ProfileUiState.Loading -> ProfileLoading()
            ProfileUiState.Error -> ProfileError(onRetry = onRetry)
            is ProfileUiState.Content -> ProgressSections(uiState.progression, onGoToExplore)
        }
        appSection()
    }
}

@Composable
private fun ProgressSections(
    progression: PlayerProgression,
    onGoToExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cards = remember(progression) { territoryCards(progression) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space24)) {
        Column(verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
            Level(progression.level)
            Totals(progression)
        }
        Territories(cards = cards, onGoToExplore = onGoToExplore.takeIf { progression.journeysCount == 0 })
        Achievements(achievementsOutsideTerritories(progression))
        StopsByMode(progression.modeProgress)
    }
}
