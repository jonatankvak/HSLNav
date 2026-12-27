package com.proj.hslnav.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.proj.hslnav.core.data.recording.FieldRecorderStatus
import com.proj.hslnav.core.designsystem.HslNavConfirmationDialog
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme
import java.util.Locale

private const val TAG_SECTION = "profile_field_recording_section"
private const val TAG_TOGGLE = "profile_field_recording_toggle"
private const val TAG_DELETE = "profile_field_recording_delete"

@Composable
internal fun FieldRecordingSection(
    status: FieldRecorderStatus,
    isDeleting: Boolean,
    deleteFailed: Boolean,
    onToggle: (Boolean) -> Unit,
    onDeleteRecordings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    var isConfirmingDelete by rememberSaveable { mutableStateOf(false) }

    if (isConfirmingDelete) {
        HslNavConfirmationDialog(
            title = "Delete all recordings?",
            text = "This removes every field recording file from this phone. It cannot be undone.",
            confirmLabel = "Delete recordings",
            dismissLabel = "Cancel",
            onConfirm = {
                isConfirmingDelete = false
                onDeleteRecordings()
            },
            onDismiss = { isConfirmingDelete = false },
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(TAG_SECTION),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
    ) {
        Text(
            text = "Field recording",
            style = MaterialTheme.typography.titleLarge,
            color = colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = "Recording is on by default for field testing. Exact coordinates and nearby vehicle " +
                "positions stay on this phone and are never uploaded or backed up.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
        )
        HorizontalDivider(thickness = HslNavDimens.Hairline, color = colors.hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HslNavDimens.MinTouchTarget)
                .toggleable(
                    value = status.isEnabled,
                    role = Role.Switch,
                    onValueChange = onToggle,
                )
                .padding(vertical = HslNavDimens.Space4)
                .testTag(TAG_TOGGLE),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = HslNavDimens.Space12),
                verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4),
            ) {
                Text(
                    text = "Field recording",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary,
                )
                Text(
                    text = formatFieldRecorderStatus(status),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status.stoppedReason != null) colors.liveOnSoft else colors.inkSecondary,
                )
            }
            Switch(
                checked = status.isEnabled,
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
        HorizontalDivider(thickness = HslNavDimens.Hairline, color = colors.hairline)
        if (deleteFailed) {
            Text(
                text = "Recordings could not be deleted. Please try again.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.liveOnSoft,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        HslNavSecondaryButton(
            text = if (isDeleting) "Deleting…" else "Delete recordings",
            onClick = { isConfirmingDelete = true },
            enabled = !isDeleting && (status.fileCount > 0 || status.totalSizeBytes > 0L),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_DELETE),
        )
    }
}

internal fun formatFieldRecorderStatus(status: FieldRecorderStatus): String = when {
    status.stoppedReason != null -> "Stopped: ${status.stoppedReason}"
    !status.isEnabled -> if (status.fileCount == 0) {
        "Off"
    } else {
        "Off · ${formatFileSummary(status.fileCount, status.totalSizeBytes)}"
    }
    status.fileCount == 0 -> "On · Starting…"
    else -> "On · ${formatFileSummary(status.fileCount, status.totalSizeBytes)}"
}

private fun formatFileSummary(fileCount: Int, totalSizeBytes: Long): String {
    val filesLabel = if (fileCount == 1) "1 file" else "$fileCount files"
    val sizeLabel = when {
        totalSizeBytes < BYTES_PER_KB -> "$totalSizeBytes B"
        totalSizeBytes < BYTES_PER_MB -> String.format(Locale.US, "%.1f KB", totalSizeBytes / BYTES_PER_KB.toDouble())
        totalSizeBytes < BYTES_PER_GB -> String.format(Locale.US, "%.1f MB", totalSizeBytes / BYTES_PER_MB.toDouble())
        else -> String.format(Locale.US, "%.2f GB", totalSizeBytes / BYTES_PER_GB.toDouble())
    }
    return "$filesLabel · $sizeLabel"
}

private const val BYTES_PER_KB = 1_024L
private const val BYTES_PER_MB = 1_024L * 1_024L
private const val BYTES_PER_GB = 1_024L * 1_024L * 1_024L
