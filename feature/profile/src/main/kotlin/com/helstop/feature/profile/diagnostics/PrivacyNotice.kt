package com.helstop.feature.profile.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.helstop.core.data.privacy.DataController
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopSecondaryButton
import com.helstop.core.designsystem.HelStopTheme

private const val OPEN_NOTICE = "Read the privacy notice"

/** The five points that the player has to know before they can agree. */
@Composable
internal fun DiagnosticsSummary(controller: DataController, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
        DiagnosticsNotice(controller).summary.forEach { point -> NoticeSection(point) }
    }
}

@Composable
internal fun PrivacyNoticeButton(controller: DataController, modifier: Modifier = Modifier) {
    PrivacyNoticeOpener(controller) { onOpen ->
        HelStopSecondaryButton(text = OPEN_NOTICE, onClick = onOpen, modifier = modifier, maxLines = 2)
    }
}

/** Quieter than [PrivacyNoticeButton], so that it does not look like a third answer to the question. */
@Composable
internal fun PrivacyNoticeLink(controller: DataController, modifier: Modifier = Modifier) {
    PrivacyNoticeOpener(controller) { onOpen ->
        Box(
            modifier = modifier
                .heightIn(min = HelStopDimens.MinTouchTarget)
                .clickable(role = Role.Button, onClick = onOpen),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = OPEN_NOTICE,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                ),
                color = HelStopTheme.colors.inkSecondary,
            )
        }
    }
}

@Composable
private fun PrivacyNoticeOpener(controller: DataController, content: @Composable (onOpen: () -> Unit) -> Unit) {
    var isNoticeOpen by rememberSaveable { mutableStateOf(false) }
    if (isNoticeOpen) {
        PrivacyNoticeDialog(controller = controller, onClose = { isNoticeOpen = false })
    }
    content { isNoticeOpen = true }
}

@Composable
internal fun PrivacyNoticeDialog(
    controller: DataController,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        DarkSystemBarIcons()
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.canvas)
                .safeDrawingPadding()
                .padding(HelStopDimens.Space20),
            verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space16),
        ) {
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space16),
                ) {
                    Text(
                        text = "Privacy notice for crash and problem reports",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.inkPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                    DiagnosticsNotice(controller).sections.forEach { section -> NoticeSection(section) }
                }
            }
            HelStopSecondaryButton(
                text = "Close",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun NoticeSection(section: DiagnosticsNotice.Section, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = section.title,
            style = MaterialTheme.typography.titleMedium,
            color = HelStopTheme.colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = section.text,
            style = MaterialTheme.typography.bodyMedium,
            color = HelStopTheme.colors.inkSecondary,
        )
    }
}

/** A dialog has its own window, which shows white icons on our light background by default. */
@Composable
private fun DarkSystemBarIcons() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }
}
