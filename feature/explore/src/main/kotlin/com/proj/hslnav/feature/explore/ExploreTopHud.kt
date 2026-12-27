package com.proj.hslnav.feature.explore

import androidx.compose.foundation.background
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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavFilterChip
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavLevelHudPill
import com.proj.hslnav.core.designsystem.HslNavMapOverlayPill
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.TransitMode

@Composable
internal fun ExploreTopHud(
    uiState: ExploreUiState,
    isNearbySheetHidden: Boolean,
    onSelectModeFilter: (TransitMode?) -> Unit,
    onRetry: () -> Unit,
    onAllowLocation: () -> Unit,
    onTurnOnLocation: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space16),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HslNavLevelHudPill(
                level = uiState.progress.playerLevel,
                totalXp = uiState.progress.totalXp,
                levelProgressFraction = uiState.progress.levelProgressFraction,
                onClick = onOpenProfile,
                modifier = Modifier.testTag(ExploreTestTags.LevelPill),
            )
            Spacer(modifier = Modifier.size(HslNavDimens.Space8))
            TerritorySummaryPill(
                territoryName = uiState.currentTerritoryName,
                discoveredCount = uiState.progress.territoryDiscoveredCount,
                claimCount = uiState.progress.territoryClaimCount,
                modifier = Modifier.weight(1f, fill = false),
            )
        }

        uiState.fieldRecordingStoppedReason?.let { reason ->
            FieldRecordingStoppedPill(
                reason = reason,
                modifier = Modifier.padding(horizontal = HslNavDimens.Space16),
            )
        }

        if (!uiState.isOngoingJourneyActive) {
            ModeFilterRow(
                modes = uiState.availableModeFilters,
                selectedMode = uiState.selectedModeFilter,
                onSelectMode = onSelectModeFilter,
            )

            if (uiState.isCityPreview) {
                CityPreviewPill(
                    locationState = uiState.locationState,
                    onAllowLocation = onAllowLocation,
                    onTurnOnLocation = onTurnOnLocation,
                    modifier = Modifier.padding(horizontal = HslNavDimens.Space16),
                )
            }

            // The Nearby sheet explains missing stops itself. The map only does it while the sheet is hidden.
            if (isNearbySheetHidden && uiState.filteredItems.isEmpty()) {
                HslNavSurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HslNavDimens.Space16)
                        .testTag(ExploreTestTags.NearbyStatusCard),
                    floatingOverMap = true,
                    contentPadding = PaddingValues(horizontal = HslNavDimens.Space16, vertical = HslNavDimens.Space12),
                ) {
                    NearbyStatus(
                        nearbyTransitState = uiState.nearbyTransitState,
                        selectedMode = uiState.selectedModeFilter,
                        onRetry = onRetry,
                        onClearFilter = { onSelectModeFilter(null) },
                    )
                }
            } else if (uiState.isOfflineFallback) {
                OfflineStopsPill(
                    onRetry = onRetry,
                    modifier = Modifier.padding(horizontal = HslNavDimens.Space16),
                )
            }
        }
    }
}

@Composable
private fun TerritorySummaryPill(
    territoryName: String,
    discoveredCount: Int,
    claimCount: Int,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
        modifier = modifier.testTag(ExploreTestTags.TerritoryPill),
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space12, vertical = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(HslNavDimens.LiveDotSize)
                .clip(CircleShape)
                .background(colors.action),
        )
        Text(
            text = territoryName,
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (claimCount > 0) {
            HslNavTabularText(
                text = "$discoveredCount / $claimCount",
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
    onAllowLocation: () -> Unit,
    onTurnOnLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (locationState) {
        LocationState.PermissionRequired -> CityPreviewPill(
            message = "City preview",
            actionLabel = "Allow location",
            onAction = onAllowLocation,
            modifier = modifier,
        )

        LocationState.ProviderDisabled -> CityPreviewPill(
            message = "Location unavailable",
            actionLabel = "Turn on location",
            onAction = onTurnOnLocation,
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
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
        modifier = modifier
            .heightIn(min = if (onAction != null) HslNavDimens.MinTouchTarget + HslNavDimens.TactileLip else 0.dp)
            .testTag(ExploreTestTags.CityPreviewBanner)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space12, vertical = 6.dp),
        onClick = onAction,
    ) {
        Icon(
            imageVector = HslNavIcons.Explore,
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
            .padding(horizontal = HslNavDimens.Space16)
            .selectableGroup()
            .testTag(ExploreTestTags.ModeFilterRow),
        horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HslNavFilterChip(
            label = "All",
            selected = selectedMode == null,
            onClick = { onSelectMode(null) },
            modeTone = null,
            modifier = Modifier.testTag(ExploreTestTags.modeChip(null)),
        )
        modes.forEach { mode ->
            HslNavFilterChip(
                label = mode.displayLabel(),
                selected = selectedMode == mode,
                onClick = { onSelectMode(mode) },
                modeTone = mode.toModeTone(),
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
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
        containerColor = colors.surfaceSubtle,
        contentColor = colors.inkPrimary,
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space12, vertical = 6.dp),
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

@Composable
private fun FieldRecordingStoppedPill(
    reason: String,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
        containerColor = colors.liveSoft,
        contentColor = colors.liveOnSoft,
        borderColor = colors.live,
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space12, vertical = 6.dp),
        modifier = modifier
            .testTag(ExploreTestTags.FieldRecordingStoppedBanner)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = "Field recording stopped · $reason",
            style = MaterialTheme.typography.labelMedium,
            color = colors.liveOnSoft,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
