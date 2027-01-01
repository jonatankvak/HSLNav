package com.helstop.feature.profile.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.helstop.core.data.privacy.DataController
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopSecondaryButton
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.feature.profile.PageIconButton

/** Above this font scale, the two answers stand below each other (`DESIGN.md` §7.4). */
private const val MAX_FONT_SCALE_SIDE_BY_SIDE = 1.3f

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
                .background(HelStopTheme.colors.canvas),
        )
    }
}

/** The same question, asked because the player turned the switch on. Closing it leaves reports off. */
@Composable
internal fun DiagnosticsQuestionRoute(
    viewModel: DiagnosticsViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    (uiState as? DiagnosticsUiState.Shown)?.let { state ->
        DiagnosticsQuestionScreen(
            controller = state.controller,
            onAnswer = { isGranted ->
                viewModel.onAnswer(isGranted)
                onClose()
            },
            modifier = modifier,
            onClose = onClose,
        )
    }
}

/** @param onClose leaves without an answer, or null when the app waits for one. */
@Composable
internal fun DiagnosticsQuestionScreen(
    controller: DataController,
    onAnswer: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    val colors = HelStopTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (onClose != null) {
            PageIconButton(
                icon = HelStopIcons.Close,
                contentDescription = "Close",
                onClick = onClose,
                modifier = Modifier.padding(start = HelStopDimens.Space4),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = HelStopDimens.Space20,
                    top = if (onClose == null) HelStopDimens.Space20 else HelStopDimens.Space4,
                    end = HelStopDimens.Space20,
                ),
        ) {
            Text(
                text = "Send crash and problem reports?",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.inkPrimary,
                modifier = Modifier
                    .padding(bottom = HelStopDimens.Space12)
                    .semantics { heading() },
            )
            DiagnosticsSummary(controller)
            PrivacyNoticeLink(controller)
        }
        Answers(onAnswer = onAnswer, modifier = Modifier.padding(HelStopDimens.Space20))
    }
}

/** The same style and size for both, so that neither answer is easier to give. */
@Composable
private fun Answers(onAnswer: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val isStacked = LocalDensity.current.fontScale > MAX_FONT_SCALE_SIDE_BY_SIDE
    val answers = listOf(false to "Don't send", true to "Send reports")
    if (isStacked) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
            answers.forEach { (isGranted, label) ->
                HelStopSecondaryButton(
                    text = label,
                    onClick = { onAnswer(isGranted) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    } else {
        Row(
            modifier = modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
        ) {
            answers.forEach { (isGranted, label) ->
                HelStopSecondaryButton(
                    text = label,
                    onClick = { onAnswer(isGranted) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    maxLines = 2,
                )
            }
        }
    }
}
