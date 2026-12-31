package com.helstop.core.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Asks before an action that cannot be undone. The safe choice is the prominent button. */
@Composable
fun HelStopConfirmationDialog(
    title: String,
    text: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8)) {
                HelStopPrimaryButton(
                    text = dismissLabel,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
                HelStopSecondaryButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        containerColor = colors.surface,
        titleContentColor = colors.inkPrimary,
        textContentColor = colors.inkSecondary,
        modifier = modifier.border(HelStopDimens.BorderStrong, colors.borderStrong, AlertDialogDefaults.shape),
    )
}
