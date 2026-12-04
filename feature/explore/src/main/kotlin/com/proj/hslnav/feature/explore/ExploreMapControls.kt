package com.proj.hslnav.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavMapOverlayPill
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

@Composable
internal fun ExploreMapActionOverlay(
    selectedItem: NearbyTransitItem?,
    isSelectedItemDiscovered: Boolean,
    showRestoreSheetPill: Boolean,
    nearbyCount: Int,
    onRestoreSheet: () -> Unit,
    onDismissSelectedStop: () -> Unit,
    onStartJourney: () -> Unit,
    onRecenterMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (showRestoreSheetPill) {
            RestoreNearbySheetPill(
                nearbyCount = nearbyCount,
                onClick = onRestoreSheet,
                modifier = Modifier
                    .padding(horizontal = HslNavDimens.Space16)
                    .padding(bottom = HslNavDimens.Space8),
            )
        }

        selectedItem?.let { item ->
            SelectedStopCard(
                item = item,
                discovered = isSelectedItemDiscovered,
                onDismiss = onDismissSelectedStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HslNavDimens.Space16)
                    .padding(bottom = HslNavDimens.Space8),
            )
        }

        StartJourneyActionRow(
            onStartJourney = onStartJourney,
            onRecenterMap = onRecenterMap,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HslNavDimens.Space16)
                .padding(bottom = HslNavDimens.Space12),
        )
    }
}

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
            text = "Nearby",
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkPrimary,
            maxLines = 1,
        )
        HslNavTabularText(
            text = "$nearbyCount",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun StartJourneyActionRow(
    onStartJourney: () -> Unit,
    onRecenterMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HslNavPrimaryButton(
            text = "Start journey",
            onClick = onStartJourney,
            floatingOverMap = true,
            trailingIcon = HslNavIcons.ArrowForward,
            modifier = Modifier
                .weight(1f)
                .testTag(ExploreTestTags.StartJourneyButton),
        )
        Spacer(modifier = Modifier.width(HslNavDimens.Space12))
        RecenterMapButton(onClick = onRecenterMap)
    }
}

@Composable
private fun RecenterMapButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HslNavMapOverlayPill(
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
        modifier = modifier.testTag(ExploreTestTags.RecenterButton),
    ) {
        Icon(
            imageVector = HslNavIcons.Recenter,
            contentDescription = "Recenter map",
            modifier = Modifier.size(20.dp),
            tint = HslNavTheme.colors.inkPrimary,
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
                    tint = colors.inkMuted,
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
    Text(
        text = if (discovered) "Discovered" else "Undiscovered",
        style = MaterialTheme.typography.labelSmall,
        color = if (discovered) colors.accentOnSoft else colors.inkMuted,
        modifier = modifier
            .clip(RoundedCornerShape(HslNavDimens.RadiusPill))
            .background(if (discovered) colors.accentSoft else colors.surfaceSubtle)
            .padding(horizontal = HslNavDimens.Space8, vertical = 2.dp),
    )
}
