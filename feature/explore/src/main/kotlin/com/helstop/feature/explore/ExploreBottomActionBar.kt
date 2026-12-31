package com.helstop.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopChallengeCard
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopMapIconButton
import com.helstop.core.designsystem.HelStopMapOverlayPill
import com.helstop.core.designsystem.HelStopModeBadge
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopSecondaryButton
import com.helstop.core.designsystem.HelStopSurfaceCard
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.designsystem.compactLabel
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.dominantTransitMode

@Composable
internal fun ExploreBottomActionBar(
    uiState: ExploreUiState,
    showRestoreSheetPill: Boolean,
    onRestoreSheet: () -> Unit,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(horizontal = HelStopDimens.Space16)
            .padding(bottom = HelStopDimens.Space12),
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showRestoreSheetPill) {
                RestoreNearbySheetPill(
                    nearbyCount = uiState.stops.nearby.size,
                    onClick = onRestoreSheet,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = HelStopDimens.Space8),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            HelStopMapIconButton(
                icon = HelStopIcons.Recenter,
                contentDescription = "Recenter map",
                onClick = { onEvent(ExploreEvent.RecenterMap) },
                modifier = Modifier.testTag(ExploreTestTags.RecenterButton),
            )
        }

        val selectedStop = uiState.selectedStop
        if (selectedStop != null) {
            SelectedStopCard(
                stop = selectedStop,
                onDismiss = { onEvent(ExploreEvent.SelectStop(null)) },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            val challengeCardModifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .layout { measurable, constraints ->
                    // Reserve space for the controls first. Only place a complete challenge card.
                    val card = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
                    if (card.height <= constraints.maxHeight) {
                        layout(card.width, card.height) { card.placeRelative(0, 0) }
                    } else {
                        layout(card.width, 0) {}
                    }
                }
                .testTag(ExploreTestTags.ProgressChallengeCard)
            val suggestedChallenge = uiState.progression.activeSuggestedChallenge
            if (suggestedChallenge != null) {
                val count = "${suggestedChallenge.currentCount} / ${suggestedChallenge.targetCount}"
                val description = suggestedChallenge.description
                HelStopChallengeCard(
                    eyebrow = "Suggested challenge",
                    title = suggestedChallenge.title,
                    subtitle = if (description.isNotBlank()) "$count · $description" else count,
                    xpRewardLabel = "+${suggestedChallenge.xpReward} XP",
                    modifier = challengeCardModifier,
                )
            } else if (uiState.hasCompletedAllChallenges) {
                HelStopChallengeCard(
                    eyebrow = "All challenges complete",
                    title = "Helsinki network explorer",
                    subtitle = "Keep riding to discover more stops and claim territories.",
                    xpRewardLabel = "Complete",
                    modifier = challengeCardModifier,
                )
            }
        }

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

        HelStopPrimaryButton(
            text = "Start journey",
            onClick = { onEvent(ExploreEvent.StartJourney) },
            trailingIcon = HelStopIcons.ArrowForward,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(ExploreTestTags.StartJourneyButton),
        )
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

@Composable
private fun RestoreNearbySheetPill(
    nearbyCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopMapOverlayPill(
        onClick = onClick,
        modifier = modifier.testTag(ExploreTestTags.NearbySheetToggle),
    ) {
        Text(
            text = "Nearby stops",
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        HelStopTabularText(
            text = "$nearbyCount",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SelectedStopCard(
    stop: ExploreStop,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = stop.item
    val colors = HelStopTheme.colors
    val kindLabel = when (item.location.kind) {
        TransitLocationKind.STATION -> "Station"
        TransitLocationKind.STOP -> "Stop"
    }
    val modesText = item.location.modes
        .joinToString(" · ") { it.compactLabel }
        .ifEmpty { kindLabel }

    HelStopSurfaceCard(
        modifier = modifier.testTag(ExploreTestTags.SelectedStopCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(
            start = HelStopDimens.Space12,
            end = HelStopDimens.Space8,
            top = 10.dp,
            bottom = 10.dp,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
        ) {
            HelStopModeBadge(mode = item.location.modes.dominantTransitMode())
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
                ) {
                    Text(
                        text = item.location.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    DiscoveryStatusBadge(discovered = stop.discovered)
                }
                HelStopTabularText(
                    text = "$kindLabel · $modesText · ${item.walkingDistanceMeters} m",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = HelStopIcons.Close,
                    contentDescription = "Dismiss stop details",
                    tint = colors.inkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DiscoveryStatusBadge(
    discovered: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    if (discovered) {
        Text(
            text = "Discovered",
            style = MaterialTheme.typography.labelSmall,
            color = colors.actionOnSoft,
            modifier = modifier
                .clip(RoundedCornerShape(HelStopDimens.RadiusPill))
                .background(colors.actionSoft)
                .border(HelStopDimens.Hairline, colors.actionOnSoft, RoundedCornerShape(HelStopDimens.RadiusPill))
                .padding(horizontal = HelStopDimens.Space8, vertical = 2.dp),
        )
    } else {
        HelStopXpPill(
            text = "+10 XP",
            modifier = modifier,
        )
    }
}
