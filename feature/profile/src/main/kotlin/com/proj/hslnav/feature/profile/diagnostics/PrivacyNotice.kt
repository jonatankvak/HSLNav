package com.proj.hslnav.feature.profile.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.proj.hslnav.core.data.privacy.DataController
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme

@Composable
internal fun DiagnosticsSummary(controller: DataController, modifier: Modifier = Modifier) {
    var isNoticeOpen by rememberSaveable { mutableStateOf(false) }
    if (isNoticeOpen) {
        PrivacyNoticeDialog(controller = controller, onClose = { isNoticeOpen = false })
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12)) {
        DiagnosticsNotice(controller).summary.forEach { paragraph ->
            Text(
                text = paragraph,
                style = MaterialTheme.typography.bodyMedium,
                color = HslNavTheme.colors.inkSecondary,
            )
        }
        HslNavSecondaryButton(
            text = "Read the privacy notice",
            onClick = { isNoticeOpen = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun PrivacyNoticeDialog(
    controller: DataController,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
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
                .padding(HslNavDimens.Space20),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
        ) {
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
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
            HslNavSecondaryButton(
                text = "Close",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun NoticeSection(section: DiagnosticsNotice.Section, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4),
    ) {
        Text(
            text = section.title,
            style = MaterialTheme.typography.titleMedium,
            color = HslNavTheme.colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = section.text,
            style = MaterialTheme.typography.bodyMedium,
            color = HslNavTheme.colors.inkSecondary,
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
