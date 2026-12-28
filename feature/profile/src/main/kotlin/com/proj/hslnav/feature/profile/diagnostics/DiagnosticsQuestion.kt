package com.proj.hslnav.feature.profile.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.data.privacy.DataController
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme

/**
 * Asks for consent once, before the rest of the app opens. Both answers lead to the same app. When
 * the answer cannot be saved, the player can continue and is asked again the next time.
 */
@Composable
fun DiagnosticsQuestionGate(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    DiagnosticsQuestionGate(modifier = modifier, viewModel = hiltViewModel(), content = content)
}

@Composable
internal fun DiagnosticsQuestionGate(
    viewModel: DiagnosticsViewModel,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Once the app is open it stays open, whatever the player changes in Profile.
    var isAnswered by rememberSaveable { mutableStateOf(false) }
    val question = (uiState as? DiagnosticsUiState.Shown)?.takeIf { it.needsAnswer }
    when {
        isAnswered || (question == null && uiState != DiagnosticsUiState.Loading) -> content()
        question != null -> DiagnosticsQuestionScreen(
            controller = question.controller,
            onAnswer = { isGranted ->
                isAnswered = true
                viewModel.onAnswer(isGranted)
            },
            modifier = modifier,
        )
        else -> Box(
            modifier
                .fillMaxSize()
                .background(HslNavTheme.colors.canvas),
        )
    }
}

@Composable
internal fun DiagnosticsQuestionScreen(
    controller: DataController,
    onAnswer: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(HslNavDimens.Space20),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
        ) {
            Text(
                text = "Send crash and problem reports?",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.inkPrimary,
                modifier = Modifier.semantics { heading() },
            )
            DiagnosticsSummary(controller)
        }
        // The same style and size for both, so that neither answer is easier to give.
        Row(horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
            HslNavSecondaryButton(
                text = "Don't send",
                onClick = { onAnswer(false) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
            HslNavSecondaryButton(
                text = "Send reports",
                onClick = { onAnswer(true) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
}
