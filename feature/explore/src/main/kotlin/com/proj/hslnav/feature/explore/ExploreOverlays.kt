package com.proj.hslnav.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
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
import com.proj.hslnav.core.designsystem.HslNavMapOverlayPill
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.TransitMode

@Composable
internal fun ExploreTopChrome(
    uiState: ExploreUiState,
    onSelectModeFilter: (TransitMode?) -> Unit,
    onRetry: () -> Unit,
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
            TerritorySummaryPill(
                territoryName = uiState.currentTerritoryName,
                discoveredCount = uiState.progress.territoryDiscoveredCount,
                targetCount = uiState.progress.territoryTargetCount,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.size(HslNavDimens.Space8))
            LevelIndicatorPill(
                level = uiState.progress.playerLevel,
                totalXp = uiState.progress.totalXp,
            )
        }

        ModeFilterRow(
            modes = uiState.availableModeFilters,
            selectedMode = uiState.selectedModeFilter,
            onSelectMode = onSelectModeFilter,
        )

        if (uiState.isExploringRemotely) {
            RemoteExplorePill(
                modifier = Modifier.padding(horizontal = HslNavDimens.Space16),
            )
        }

        MapStatusOverlay(
            nearbyTransitState = uiState.nearbyTransitState,
            isFilteredEmpty = uiState.isFilteredEmpty,
            selectedMode = uiState.selectedModeFilter,
            onRetry = onRetry,
            onClearFilter = { onSelectModeFilter(null) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space16),
        )
    }
}

@Composable
private fun TerritorySummaryPill(
    territoryName: String,
    discoveredCount: Int,
    targetCount: Int,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
        modifier = modifier.testTag(ExploreTestTags.TerritoryPill),
    ) {
        Box(
            modifier = Modifier
                .size(HslNavDimens.LiveDotSize)
                .clip(CircleShape)
                .background(colors.accent),
        )
        Text(
            text = territoryName,
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        HslNavTabularText(
            text = "$discoveredCount / $targetCount",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun LevelIndicatorPill(
    level: Int,
    totalXp: Int,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
        modifier = modifier.testTag(ExploreTestTags.LevelPill),
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space12, vertical = 9.dp),
    ) {
        HslNavTabularText(
            text = "Lv $level",
            style = MaterialTheme.typography.labelMedium,
            color = colors.accent,
            maxLines = 1,
        )
        HslNavTabularText(
            text = "$totalXp XP",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun RemoteExplorePill(
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
        modifier = modifier.testTag(ExploreTestTags.RemoteExploreBanner),
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space12, vertical = 6.dp),
    ) {
        Icon(
            imageVector = HslNavIcons.Explore,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.accent,
        )
        Text(
            text = "Exploring Helsinki remotely",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ModeFilterRow(
    modes: List<TransitMode>,
    selectedMode: TransitMode?,
    onSelectMode: (TransitMode?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ExploreTestTags.ModeFilterRow),
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space16),
        horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "ALL") {
            HslNavFilterChip(
                label = "All",
                selected = selectedMode == null,
                onClick = { onSelectMode(null) },
                modifier = Modifier.testTag(ExploreTestTags.modeChip(null)),
            )
        }
        items(items = modes, key = { it.name }) { mode ->
            HslNavFilterChip(
                label = mode.displayLabel(),
                selected = selectedMode == mode,
                onClick = { onSelectMode(mode) },
                modifier = Modifier.testTag(ExploreTestTags.modeChip(mode)),
            )
        }
    }
}

@Composable
private fun MapStatusOverlay(
    nearbyTransitState: NearbyTransitUiState,
    isFilteredEmpty: Boolean,
    selectedMode: TransitMode?,
    onRetry: () -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors

    when {
        nearbyTransitState is NearbyTransitUiState.Loading -> {
            Box(modifier = modifier) {
                HslNavMapOverlayPill(
                    modifier = Modifier
                        .testTag(ExploreTestTags.LoadingBanner)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                    Text(
                        text = "Loading nearby stops…",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        nearbyTransitState is NearbyTransitUiState.Error -> {
            StatusFeedbackCard(
                title = nearbyTransitState.reason.title(),
                message = nearbyTransitState.message(),
                actionLabel = if (nearbyTransitState.retryable) "Retry" else null,
                onAction = if (nearbyTransitState.retryable) onRetry else null,
                actionTag = ExploreTestTags.RetryButton,
                modifier = modifier.testTag(ExploreTestTags.ErrorCard),
            )
        }

        nearbyTransitState is NearbyTransitUiState.Empty -> {
            StatusFeedbackCard(
                title = "No nearby stops found",
                message = "Try refreshing to check for HSL stops in this area.",
                actionLabel = "Retry",
                onAction = onRetry,
                actionTag = ExploreTestTags.RetryButton,
                modifier = modifier.testTag(ExploreTestTags.EmptyCard),
            )
        }

        isFilteredEmpty -> {
            val modeLabel = selectedMode?.displayLabel()?.lowercase() ?: "selected"
            StatusFeedbackCard(
                title = "No $modeLabel stops nearby",
                message = "Switch back to all modes to view nearby stops on the map.",
                actionLabel = "Show all",
                onAction = onClearFilter,
                actionTag = ExploreTestTags.ClearFilterButton,
                modifier = modifier.testTag(ExploreTestTags.FilteredEmptyCard),
            )
        }
    }
}

@Composable
private fun StatusFeedbackCard(
    title: String,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    actionTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavSurfaceCard(
        modifier = modifier,
        floatingOverMap = true,
        contentPadding = PaddingValues(horizontal = HslNavDimens.Space16, vertical = HslNavDimens.Space12),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actionLabel != null && onAction != null) {
                HslNavSecondaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    modifier = Modifier.testTag(actionTag),
                )
            }
        }
    }
}

internal fun TransitMode.displayLabel(): String = when (this) {
    TransitMode.METRO -> "Metro"
    TransitMode.TRAM -> "Tram"
    TransitMode.BUS -> "Bus"
    TransitMode.TRAIN -> "Train"
    TransitMode.FERRY -> "Ferry"
    TransitMode.OTHER -> "Other"
}

private fun NearbyTransitUiError.title(): String = when (this) {
    NearbyTransitUiError.CONNECTION -> "Unable to load stops"
    NearbyTransitUiError.RATE_LIMITED -> "Too many requests"
    NearbyTransitUiError.CONFIGURATION -> "Transit data unavailable"
    NearbyTransitUiError.INVALID_REQUEST -> "Invalid area query"
    NearbyTransitUiError.INVALID_RESPONSE -> "Unexpected transit data"
    NearbyTransitUiError.UNKNOWN -> "Could not load stops"
}

private fun NearbyTransitUiState.Error.message(): String = when (reason) {
    NearbyTransitUiError.CONNECTION -> "Check your internet connection and try again."
    NearbyTransitUiError.RATE_LIMITED -> if (retryAfterSeconds != null) {
        "Digitransit rate limit reached. Try again in ${retryAfterSeconds}s."
    } else {
        "Digitransit rate limit reached. Please try again shortly."
    }
    NearbyTransitUiError.CONFIGURATION -> "Digitransit API key is missing or not authorized."
    NearbyTransitUiError.INVALID_REQUEST -> "Unable to query stops for this location."
    NearbyTransitUiError.INVALID_RESPONSE -> "The transit service returned an unreadable response."
    NearbyTransitUiError.UNKNOWN -> "Something went wrong while fetching nearby stops."
}
