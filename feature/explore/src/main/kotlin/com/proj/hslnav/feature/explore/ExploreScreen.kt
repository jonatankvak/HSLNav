package com.proj.hslnav.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.proj.hslnav.core.designsystem.HslNavBottomBar
import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavHairlineDivider
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavMapOverlayPill
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavProgressBar
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.maps.TransitMap
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

@Composable
fun ExploreRoute(
    onStartJourney: () -> Unit,
    modifier: Modifier = Modifier,
    selectedTab: HslNavBottomTab = HslNavBottomTab.Explore,
    onSelectTab: (HslNavBottomTab) -> Unit = {},
    viewModel: ExploreViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ExploreScreen(
        uiState = uiState,
        onSelectModeFilter = viewModel::onSelectModeFilter,
        onSelectStop = viewModel::onSelectStop,
        onRecenterMap = viewModel::onRecenterMap,
        onRetry = viewModel::onRetry,
        onStartJourney = onStartJourney,
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
        modifier = modifier,
    )
}

@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    onSelectModeFilter: (TransitMode?) -> Unit,
    onSelectStop: (String?) -> Unit,
    onRecenterMap: () -> Unit,
    onRetry: () -> Unit,
    onStartJourney: () -> Unit,
    modifier: Modifier = Modifier,
    selectedTab: HslNavBottomTab = HslNavBottomTab.Explore,
    onSelectTab: (HslNavBottomTab) -> Unit = {},
    mapContent: @Composable (ExploreUiState) -> Unit = { state ->
        TransitMap(
            items = state.mapItems,
            userPosition = state.userPosition,
            recenterRequest = state.recenterRequest,
            territories = state.territories,
            onItemClick = onSelectStop,
            modifier = Modifier.fillMaxSize(),
        )
    },
) {
    val colors = HslNavTheme.colors

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag(ExploreTestTags.Root),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(ExploreTestTags.MapContainer),
        ) {
            mapContent(uiState)
        }

        ExploreTopChrome(
            uiState = uiState,
            onSelectModeFilter = onSelectModeFilter,
            onRetry = onRetry,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = HslNavDimens.Space12),
        )

        ExploreBottomChrome(
            uiState = uiState,
            selectedTab = selectedTab,
            onSelectTab = onSelectTab,
            onRecenterMap = onRecenterMap,
            onDismissSelectedStop = { onSelectStop(null) },
            onStartJourney = onStartJourney,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        )
    }
}

@Composable
private fun ExploreBottomChrome(
    uiState: ExploreUiState,
    selectedTab: HslNavBottomTab,
    onSelectTab: (HslNavBottomTab) -> Unit,
    onRecenterMap: () -> Unit,
    onDismissSelectedStop: () -> Unit,
    onStartJourney: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space16, vertical = HslNavDimens.Space8),
            horizontalArrangement = Arrangement.End,
        ) {
            HslNavMapOverlayPill(
                onClick = onRecenterMap,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.testTag(ExploreTestTags.RecenterButton),
            ) {
                Icon(
                    imageVector = HslNavIcons.Recenter,
                    contentDescription = "Recenter map",
                    modifier = Modifier.size(20.dp),
                    tint = HslNavTheme.colors.inkPrimary,
                )
            }
        }

        uiState.selectedItem?.let { selectedItem ->
            SelectedStopCard(
                item = selectedItem,
                discovered = uiState.isSelectedItemDiscovered,
                onDismiss = onDismissSelectedStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HslNavDimens.Space16)
                    .padding(bottom = HslNavDimens.Space8),
            )
        }

        ExplorationProgressAndChallengeCard(
            progress = uiState.progress,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space16),
        )

        Spacer(modifier = Modifier.height(HslNavDimens.Space12))

        HslNavPrimaryButton(
            text = "Start journey",
            onClick = onStartJourney,
            floatingOverMap = true,
            trailingIcon = HslNavIcons.ArrowForward,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space16)
                .testTag(ExploreTestTags.StartJourneyButton),
        )

        Spacer(modifier = Modifier.height(HslNavDimens.Space12))

        HslNavBottomBar(
            selectedTab = selectedTab,
            onSelectTab = onSelectTab,
            modifier = Modifier.testTag(ExploreTestTags.BottomBar),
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
            start = HslNavDimens.Space16,
            end = HslNavDimens.Space8,
            top = 10.dp,
            bottom = 10.dp,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
        ) {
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
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = if (discovered) "Discovered" else "Undiscovered",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (discovered) colors.accentOnSoft else colors.inkMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(HslNavDimens.RadiusPill))
                            .background(if (discovered) colors.accentSoft else colors.surfaceSubtle)
                            .padding(horizontal = HslNavDimens.Space8, vertical = 2.dp),
                    )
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
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ExplorationProgressAndChallengeCard(
    progress: SimulatedExplorationProgress,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors

    HslNavSurfaceCard(
        modifier = modifier.testTag(ExploreTestTags.ProgressChallengeCard),
        floatingOverMap = true,
        contentPadding = PaddingValues(HslNavDimens.Space16),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Network explored",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSecondary,
            )
            HslNavTabularText(
                text = "${progress.discoveredStopsCount} / ${progress.totalAreaStopsCount} stops",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkPrimary,
            )
        }
        Spacer(modifier = Modifier.height(HslNavDimens.Space8))
        HslNavProgressBar(progress = progress.explorationProgressFraction)

        Spacer(modifier = Modifier.height(HslNavDimens.Space12))
        HslNavHairlineDivider()
        Spacer(modifier = Modifier.height(HslNavDimens.Space12))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Suggested challenge",
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
            )
            HslNavTabularText(
                text = "+${progress.challengeXpReward} XP",
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentOnSoft,
                modifier = Modifier
                    .clip(RoundedCornerShape(HslNavDimens.RadiusPill))
                    .background(colors.accentSoft)
                    .padding(horizontal = HslNavDimens.Space8, vertical = 2.dp),
            )
        }
        Spacer(modifier = Modifier.height(HslNavDimens.Space4))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = progress.challengeTitle,
                style = MaterialTheme.typography.titleSmall,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.size(HslNavDimens.Space8))
            HslNavTabularText(
                text = "${progress.challengeCurrentCount} / ${progress.challengeTargetCount}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSecondary,
            )
        }
        Spacer(modifier = Modifier.height(HslNavDimens.Space8))
        HslNavProgressBar(progress = progress.challengeProgressFraction)
    }
}
