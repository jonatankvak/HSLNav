package com.helstop.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopMapIconButton
import com.helstop.core.designsystem.HelStopSecondaryButton
import com.helstop.core.designsystem.HelStopSurfaceCard
import com.helstop.core.designsystem.HelStopTheme

/** What floats over the map, just above the **Explore Panel** or the **Journey Strip**. */
@Composable
internal fun ExploreMapControls(
    uiState: ExploreUiState,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(horizontal = HelStopDimens.Space16)
            .padding(bottom = HelStopDimens.Space12),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
    ) {
        HelStopMapIconButton(
            icon = HelStopIcons.Recenter,
            contentDescription = "Recenter map",
            onClick = { onEvent(ExploreEvent.RecenterMap) },
            modifier = Modifier.testTag(ExploreTestTags.RecenterButton),
        )

        if (uiState.preciseLocationNeededForStart) {
            StartNoticeCard(
                title = "Precise location needed",
                body = "Allow precise location to start a live journey and match your ride.",
                actionLabel = "Allow precise location",
                onAction = { onEvent(ExploreEvent.StartJourney) },
                onDismiss = { onEvent(ExploreEvent.DismissStartNotice) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.PreciseLocationPromptBanner),
            )
        } else if (uiState.startJourneyError) {
            StartNoticeCard(
                title = "Could not start journey",
                body = "Check available storage on your phone and try again.",
                actionLabel = null,
                onAction = null,
                onDismiss = { onEvent(ExploreEvent.DismissStartNotice) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.StartJourneyErrorBanner),
            )
        }
    }
}

@Composable
private fun StartNoticeCard(
    title: String,
    body: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopSurfaceCard(
        modifier = modifier,
        floatingOverMap = true,
        contentPadding = PaddingValues(
            start = HelStopDimens.Space16,
            end = HelStopDimens.Space8,
            top = HelStopDimens.Space12,
            bottom = HelStopDimens.Space12,
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = HelStopIcons.Close,
                        contentDescription = "Dismiss notice",
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
                modifier = Modifier.padding(end = HelStopDimens.Space8),
            )
            if (actionLabel != null && onAction != null) {
                HelStopSecondaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = HelStopDimens.Space8),
                )
            }
        }
    }
}
