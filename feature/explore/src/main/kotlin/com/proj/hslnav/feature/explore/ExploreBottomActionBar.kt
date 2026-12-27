package com.proj.hslnav.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavChallengeCard
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavMapOverlayPill
import com.proj.hslnav.core.designsystem.HslNavModeTone
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavRecenterFab
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.HslNavXpPill
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.dominantTransitMode
import kotlinx.coroutines.delay

@Composable
internal fun ExploreBottomActionBar(
    progress: ExploreProgressUiModel,
    selectedItem: NearbyTransitItem?,
    isSelectedItemDiscovered: Boolean,
    showRestoreSheetPill: Boolean,
    nearbyCount: Int,
    onRestoreSheet: () -> Unit,
    onDismissSelectedStop: () -> Unit,
    onStartJourney: () -> Unit,
    onRecenterMap: () -> Unit,
    modifier: Modifier = Modifier,
    preciseLocationNeededForStart: Boolean = false,
    startJourneyError: Boolean = false,
    isFieldRecordingActive: Boolean = false,
    lastProblemMarkEpochMillis: Long? = null,
    onAllowPreciseLocation: () -> Unit = {},
    onDismissStartNotice: () -> Unit = {},
    onMarkProblem: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .padding(horizontal = HslNavDimens.Space16)
            .padding(bottom = HslNavDimens.Space12),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showRestoreSheetPill) {
                RestoreNearbySheetPill(
                    nearbyCount = nearbyCount,
                    onClick = onRestoreSheet,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = HslNavDimens.Space8),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isFieldRecordingActive) {
                    MarkProblemPill(
                        lastMarkEpochMillis = lastProblemMarkEpochMillis,
                        onClick = onMarkProblem,
                    )
                }
                HslNavRecenterFab(
                    onClick = onRecenterMap,
                    modifier = Modifier.testTag(ExploreTestTags.RecenterButton),
                )
            }
        }

        if (selectedItem != null) {
            SelectedStopCard(
                item = selectedItem,
                discovered = isSelectedItemDiscovered,
                onDismiss = onDismissSelectedStop,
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
            val challenge = progress.activeChallenge
            if (challenge != null) {
                val challengeSubtitle = if (challenge.description.isNotBlank()) {
                    "${challenge.currentCount} / ${challenge.targetCount} · ${challenge.description}"
                } else {
                    "${challenge.currentCount} / ${challenge.targetCount}"
                }
                HslNavChallengeCard(
                    eyebrow = "Suggested challenge",
                    title = challenge.title,
                    subtitle = challengeSubtitle,
                    xpRewardLabel = "+${challenge.xpReward} XP",
                    modeTone = HslNavModeTone.Tram,
                    floatingOverMap = true,
                    modifier = challengeCardModifier,
                )
            } else if (progress.hasCompletedAllChallenges) {
                HslNavChallengeCard(
                    eyebrow = "All challenges complete",
                    title = "Helsinki network explorer",
                    subtitle = "Keep riding to discover more stops and claim territories.",
                    xpRewardLabel = "Complete",
                    modeTone = HslNavModeTone.Tram,
                    floatingOverMap = true,
                    modifier = challengeCardModifier,
                )
            }
        }

        if (preciseLocationNeededForStart) {
            StartNoticeCard(
                title = "Precise location needed",
                body = "Allow precise location to start a live journey and match your ride.",
                actionLabel = "Allow precise location",
                onAction = onAllowPreciseLocation,
                onDismiss = onDismissStartNotice,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.PreciseLocationPromptBanner),
            )
        } else if (startJourneyError) {
            StartNoticeCard(
                title = "Could not start journey",
                body = "Check available storage on your phone and try again.",
                actionLabel = null,
                onAction = null,
                onDismiss = onDismissStartNotice,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExploreTestTags.StartJourneyErrorBanner),
            )
        }

        HslNavPrimaryButton(
            text = "Start journey",
            onClick = onStartJourney,
            trailingIcon = HslNavIcons.ArrowForward,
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
    val colors = HslNavTheme.colors
    HslNavSurfaceCard(
        modifier = modifier,
        floatingOverMap = true,
        contentPadding = PaddingValues(
            start = HslNavDimens.Space16,
            end = HslNavDimens.Space8,
            top = HslNavDimens.Space12,
            bottom = HslNavDimens.Space12,
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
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
                        imageVector = HslNavIcons.Close,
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
                modifier = Modifier.padding(end = HslNavDimens.Space8),
            )
            if (actionLabel != null && onAction != null) {
                HslNavSecondaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = HslNavDimens.Space8),
                )
            }
        }
    }
}

@Composable
internal fun MarkProblemPill(
    lastMarkEpochMillis: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val haptic = LocalHapticFeedback.current
    var acknowledgedMark by remember { mutableStateOf(lastMarkEpochMillis) }
    var showMarked by remember { mutableStateOf(false) }
    LaunchedEffect(lastMarkEpochMillis) {
        if (lastMarkEpochMillis != null && lastMarkEpochMillis != acknowledgedMark) {
            acknowledgedMark = lastMarkEpochMillis
            showMarked = true
            delay(MARK_FEEDBACK_MILLIS)
            showMarked = false
        }
    }
    HslNavMapOverlayPill(
        containerColor = if (showMarked) colors.rewardSoft else colors.surface,
        contentColor = if (showMarked) colors.rewardOnSoft else colors.inkPrimary,
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space12, vertical = 9.dp),
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = modifier.testTag(ExploreTestTags.MarkProblemButton),
    ) {
        Text(
            text = if (showMarked) "Problem marked" else "Mark a problem",
            style = MaterialTheme.typography.labelMedium,
            color = if (showMarked) colors.rewardOnSoft else colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val MARK_FEEDBACK_MILLIS = 2_000L

@Composable
private fun RestoreNearbySheetPill(
    nearbyCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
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
        HslNavTabularText(
            text = "$nearbyCount",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SelectedStopCard(
    item: NearbyTransitItem,
    discovered: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val primaryMode = item.location.modes.dominantTransitMode()
    val modeColors = colors.modeColors(primaryMode.toModeTone())
    val kindLabel = when (item.location.kind) {
        TransitLocationKind.STATION -> "Station"
        TransitLocationKind.STOP -> "Stop"
    }
    val modesText = item.location.modes
        .map(TransitMode::displayLabel)
        .joinToString(" · ")
        .ifEmpty { kindLabel }

    HslNavSurfaceCard(
        modifier = modifier.testTag(ExploreTestTags.SelectedStopCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(
            start = HslNavDimens.Space12,
            end = HslNavDimens.Space8,
            top = 10.dp,
            bottom = 10.dp,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(modeColors.fill)
                    .border(HslNavDimens.BorderStrong, colors.borderStrong, RoundedCornerShape(10.dp))
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = primaryMode.badgeShortCode(),
                    style = MaterialTheme.typography.labelLarge,
                    color = modeColors.onFill,
                    maxLines = 1,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                ) {
                    Text(
                        text = item.location.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    DiscoveryStatusBadge(discovered = discovered)
                }
                HslNavTabularText(
                    text = "$kindLabel · $modesText · ${item.walkingDistanceMeters} m",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = HslNavIcons.Close,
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
    val colors = HslNavTheme.colors
    if (discovered) {
        Text(
            text = "Discovered",
            style = MaterialTheme.typography.labelSmall,
            color = colors.actionOnSoft,
            modifier = modifier
                .clip(RoundedCornerShape(HslNavDimens.RadiusPill))
                .background(colors.actionSoft)
                .border(HslNavDimens.Hairline, colors.actionOnSoft, RoundedCornerShape(HslNavDimens.RadiusPill))
                .padding(horizontal = HslNavDimens.Space8, vertical = 2.dp),
        )
    } else {
        HslNavXpPill(
            text = "+10 XP",
            modifier = modifier,
        )
    }
}
