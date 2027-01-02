package com.helstop.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.helstop.core.model.TransitMode

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HelStopControlsPreview() {
    HelStopTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HelStopDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
        ) {
            HelStopProgressBar(progress = 0.65f, fillColor = HelStopTheme.colors.reward)
            HelStopProgressBar(progress = 0.5f, mark = 0.375f)
            Row(horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8)) {
                HelStopFilterChip(
                    label = "Metro",
                    selected = true,
                    onClick = {},
                    mode = TransitMode.METRO,
                )
                HelStopFilterChip(
                    label = "Tram",
                    selected = true,
                    onClick = {},
                    mode = TransitMode.TRAM,
                )
                HelStopFilterChip(
                    label = "Bus",
                    selected = false,
                    onClick = {},
                    mode = TransitMode.BUS,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            ) {
                HelStopSecondaryButton(text = "Discard", onClick = {})
                HelStopPrimaryButton(
                    text = "Start journey",
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    trailingIcon = HelStopIcons.ArrowForward,
                )
                HelStopPrimaryButton(
                    text = "Start journey",
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    isQuiet = true,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HelStopMapHudPreview() {
    HelStopTheme {
        Column(
            modifier = Modifier.padding(HelStopDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HelStopProgressRing(currentCount = 5, targetCount = 8)
                HelStopMapOverlayPill(onClick = {}) {
                    Text(text = "Nearby stops", style = MaterialTheme.typography.titleSmall)
                }
                HelStopMapIconButton(
                    icon = HelStopIcons.Recenter,
                    contentDescription = "Recenter map",
                    onClick = {},
                )
            }
            HelStopChallengeCard(
                eyebrow = "Suggested challenge",
                title = "Discover 1 Tram stop nearby",
                subtitle = "Ride past Kallion virastotalo · 0 / 1 stop",
                xpRewardLabel = "+50 XP",
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HelStopModePreview() {
    HelStopTheme {
        Column(
            modifier = Modifier.padding(HelStopDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
        ) {
            TransitMode.entries.forEach { mode ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HelStopModeBadge(mode = mode)
                    HelStopModeBadge(mode = mode, large = true)
                    HelStopModeBadge(mode = mode, large = true, filled = false)
                    HelStopModePill(mode = mode)
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HelStopSurfaceCardAndRowsPreview() {
    HelStopTheme {
        HelStopSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HelStopDimens.Space16),
            contentPadding = PaddingValues(horizontal = HelStopDimens.Space16, vertical = HelStopDimens.Space4),
        ) {
            HelStopListRow(
                title = "Kallion virastotalo",
                subtitle = "Tram · 120 m away",
                trailing = { HelStopXpPill(text = "+10 XP") },
            )
            HelStopListRow(
                title = "Hakaniemi",
                subtitle = "Metro · Tram · Visited",
                showTopDivider = true,
                trailing = {
                    Text(
                        text = "Skipped",
                        style = MaterialTheme.typography.labelMedium,
                        color = HelStopTheme.colors.inkMuted,
                    )
                },
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HelStopSettingRowsPreview() {
    HelStopTheme {
        Column(modifier = Modifier.padding(HelStopDimens.Space16)) {
            HelStopSwitchRow(title = "Switch, on", checked = true, onCheckedChange = {})
            HelStopSwitchRow(title = "Switch, off", checked = false, onCheckedChange = {})
            HelStopSettingRow(title = "Row", onClick = {}, subtitle = "With a second line")
            HelStopSettingRow(title = "Row, failed", onClick = {}, subtitle = "Please try again.", isError = true)
            HelStopSettingRow(title = "Row, disabled", onClick = {}, enabled = false)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HelStopBadgesPreview() {
    HelStopTheme {
        Column(
            modifier = Modifier.padding(HelStopDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
        ) {
            HelStopBadgeSize.entries.forEach { size ->
                Row(horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8)) {
                    HelStopRouteBadge(mode = TransitMode.METRO, routeName = "M1", size = size)
                    HelStopRouteBadge(mode = TransitMode.BUS, routeName = "1061N", size = size)
                    HelStopRouteBadge(mode = TransitMode.TRAM, routeName = null, size = size)
                    HelStopRouteBadge(mode = null, routeName = null, size = size)
                    HelStopTextBadge(text = "+2", size = size)
                    HelStopIconBadge(icon = HelStopIcons.Alert, size = size)
                }
            }
        }
    }
}
