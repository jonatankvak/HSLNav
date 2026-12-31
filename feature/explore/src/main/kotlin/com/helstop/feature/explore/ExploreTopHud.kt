package com.helstop.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopFilterChip
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopMapOverlayPill
import com.helstop.core.designsystem.HelStopProgressBar
import com.helstop.core.designsystem.HelStopSurfaceCard
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.SpaceGroteskFontFamily
import com.helstop.core.designsystem.compactLabel
import com.helstop.core.location.LocationState
import com.helstop.core.model.TransitMode

@Composable
internal fun ExploreTopHud(
    uiState: ExploreUiState,
    isNearbySheetHidden: Boolean,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HelStopDimens.Space16),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LevelHudPill(
                level = uiState.progression.level.level,
                totalXp = uiState.progression.level.totalXp,
                levelProgressFraction = uiState.progression.level.progressFraction,
                onClick = { onEvent(ExploreEvent.OpenProfile) },
                modifier = Modifier.testTag(ExploreTestTags.LevelPill),
            )
            Spacer(modifier = Modifier.size(HelStopDimens.Space8))
            TerritorySummaryPill(
                territory = uiState.currentTerritory,
                modifier = Modifier.weight(1f, fill = false),
            )
        }

        if (!uiState.isOngoingJourneyActive) {
            ModeFilterRow(
                modes = uiState.availableModeFilters,
                selectedMode = uiState.selectedModeFilter,
                onSelectMode = { mode -> onEvent(ExploreEvent.SelectModeFilter(mode)) },
            )

            if (uiState.isCityPreview) {
                CityPreviewPill(
                    locationState = uiState.locationState,
                    onEvent = onEvent,
                    modifier = Modifier.padding(horizontal = HelStopDimens.Space16),
                )
            }

            // The Nearby sheet explains missing stops itself. The map only does it while the sheet is hidden.
            if (isNearbySheetHidden && uiState.stops.nearby.isEmpty()) {
                HelStopSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HelStopDimens.Space16)
                        .testTag(ExploreTestTags.NearbyStatusCard),
                    floatingOverMap = true,
                    contentPadding = PaddingValues(
                        horizontal = HelStopDimens.Space16,
                        vertical = HelStopDimens.Space12,
                    ),
                ) {
                    NearbyStatus(
                        nearbyTransitState = uiState.nearbyTransitState,
                        selectedMode = uiState.selectedModeFilter,
                        onRetry = { onEvent(ExploreEvent.Retry) },
                        onClearFilter = { onEvent(ExploreEvent.SelectModeFilter(null)) },
                    )
                }
            } else if (uiState.isOfflineFallback) {
                OfflineStopsPill(
                    onRetry = { onEvent(ExploreEvent.Retry) },
                    modifier = Modifier.padding(horizontal = HelStopDimens.Space16),
                )
            }
        }
    }
}

/**
 * **Level & XP pill** (`DESIGN.md` §7.1): Gold level circle with ink border, tabular `LV X · Y XP`
 * readout, and mini Gold progress bar.
 */
@Composable
private fun LevelHudPill(
    level: Int,
    totalXp: Int,
    levelProgressFraction: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopMapOverlayPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Level $level, $totalXp XP"
        },
        contentPadding = PaddingValues(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(colors.reward)
                .border(HelStopDimens.BorderStrong, colors.borderStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            HelStopTabularText(
                text = "$level",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onReward,
                maxLines = 1,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HelStopTabularText(
                text = "LV $level · $totalXp XP",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                ),
                color = colors.inkPrimary,
                maxLines = 1,
            )
            HelStopProgressBar(
                progress = levelProgressFraction,
                height = HelStopDimens.MiniProgressTrackHeight,
                fillColor = colors.reward,
                modifier = Modifier.width(88.dp),
            )
        }
    }
}

@Composable
private fun TerritorySummaryPill(
    territory: ExploreCurrentTerritory,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopMapOverlayPill(
        modifier = modifier.testTag(ExploreTestTags.TerritoryPill),
        contentPadding = PaddingValues(horizontal = HelStopDimens.Space12, vertical = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(HelStopDimens.LiveDotSize)
                .clip(CircleShape)
                .background(colors.action),
        )
        Text(
            text = territory.name,
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (territory.claimCount > 0) {
            HelStopTabularText(
                text = "${territory.discoveredCount} / ${territory.claimCount}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CityPreviewPill(
    locationState: LocationState,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (locationState) {
        LocationState.PermissionRequired -> CityPreviewPill(
            message = "City preview",
            actionLabel = "Allow location",
            onAction = { onEvent(ExploreEvent.AllowLocation) },
            modifier = modifier,
        )

        LocationState.ProviderDisabled -> CityPreviewPill(
            message = "Location unavailable",
            actionLabel = "Turn on location",
            onAction = { onEvent(ExploreEvent.TurnOnLocation) },
            modifier = modifier,
        )

        LocationState.Locating -> CityPreviewPill(message = "City preview · Finding you…", modifier = modifier)

        is LocationState.Fix -> CityPreviewPill(message = "City preview · Outside HSL area", modifier = modifier)
    }
}

@Composable
private fun CityPreviewPill(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = HelStopTheme.colors
    HelStopMapOverlayPill(
        modifier = modifier
            .heightIn(min = if (onAction != null) HelStopDimens.MinTouchTarget + HelStopDimens.TactileLip else 0.dp)
            .testTag(ExploreTestTags.CityPreviewBanner)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentPadding = PaddingValues(horizontal = HelStopDimens.Space12, vertical = 6.dp),
        onClick = onAction,
    ) {
        Icon(
            imageVector = HelStopIcons.Explore,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.actionOnSoft,
        )
        Column {
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkPrimary,
            )
            if (actionLabel != null) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.actionOnSoft,
                )
            }
        }
    }
}

@Composable
private fun ModeFilterRow(
    modes: List<TransitMode>,
    selectedMode: TransitMode?,
    onSelectMode: (TransitMode?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = HelStopDimens.Space16)
            .selectableGroup()
            .testTag(ExploreTestTags.ModeFilterRow),
        horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HelStopFilterChip(
            label = "All",
            selected = selectedMode == null,
            onClick = { onSelectMode(null) },
            mode = null,
            modifier = Modifier.testTag(ExploreTestTags.modeChip(null)),
        )
        modes.forEach { mode ->
            HelStopFilterChip(
                label = mode.compactLabel,
                selected = selectedMode == mode,
                onClick = { onSelectMode(mode) },
                mode = mode,
                modifier = Modifier.testTag(ExploreTestTags.modeChip(mode)),
            )
        }
    }
}

@Composable
private fun OfflineStopsPill(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    HelStopMapOverlayPill(
        containerColor = colors.surfaceSubtle,
        contentColor = colors.inkPrimary,
        contentPadding = PaddingValues(horizontal = HelStopDimens.Space12, vertical = 6.dp),
        onClick = onRetry,
        modifier = modifier
            .testTag(ExploreTestTags.OfflineFallbackBanner)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = "Offline stops · Tap to refresh",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkSecondary,
            maxLines = 1,
        )
    }
}
