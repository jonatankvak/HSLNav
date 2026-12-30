package com.proj.hslnav.core.designsystem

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
import com.proj.hslnav.core.model.TransitMode

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true)
@Composable
private fun HslNavBottomBarPreview() {
    HslNavTheme {
        HslNavBottomBar(
            selectedTab = HslNavBottomTab.Explore,
            onSelectTab = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HslNavControlsPreview() {
    HslNavTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HslNavDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
        ) {
            HslNavProgressBar(progress = 0.65f, fillColor = HslNavTheme.colors.reward)
            Row(horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
                HslNavFilterChip(
                    label = "Metro",
                    selected = true,
                    onClick = {},
                    mode = TransitMode.METRO,
                )
                HslNavFilterChip(
                    label = "Tram",
                    selected = true,
                    onClick = {},
                    mode = TransitMode.TRAM,
                )
                HslNavFilterChip(
                    label = "Bus",
                    selected = false,
                    onClick = {},
                    mode = TransitMode.BUS,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
            ) {
                HslNavSecondaryButton(text = "Discard", onClick = {})
                HslNavPrimaryButton(
                    text = "Start journey",
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    trailingIcon = HslNavIcons.ArrowForward,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HslNavMapHudPreview() {
    HslNavTheme {
        Column(
            modifier = Modifier.padding(HslNavDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
                HslNavLevelHudPill(
                    level = 8,
                    totalXp = 1820,
                    levelProgressFraction = 0.82f,
                )
                HslNavRecenterFab(onClick = {})
            }
            HslNavChallengeCard(
                eyebrow = "Suggested challenge",
                title = "Discover 1 Tram stop nearby",
                subtitle = "Ride past Kallion virastotalo · 0 / 1 stop",
                xpRewardLabel = "+50 XP",
                mode = TransitMode.TRAM,
            )
            HslNavLivePill(elapsedText = "12:48")
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HslNavModePreview() {
    HslNavTheme {
        Column(
            modifier = Modifier.padding(HslNavDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
        ) {
            TransitMode.entries.forEach { mode ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HslNavModeBadge(mode = mode)
                    HslNavModePill(mode = mode)
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F4EE)
@Composable
private fun HslNavSurfaceCardAndRowsPreview() {
    HslNavTheme {
        HslNavSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HslNavDimens.Space16),
            contentPadding = PaddingValues(horizontal = HslNavDimens.Space16, vertical = HslNavDimens.Space4),
        ) {
            HslNavListRow(
                title = "Kallion virastotalo",
                subtitle = "Tram · 120 m away",
                trailing = { HslNavXpPill(text = "+10 XP") },
            )
            HslNavListRow(
                title = "Hakaniemi",
                subtitle = "Metro · Tram · Visited",
                muted = true,
                showTopDivider = true,
                trailing = {
                    Text(
                        text = "Skipped",
                        style = MaterialTheme.typography.labelMedium,
                        color = HslNavTheme.colors.inkMuted,
                    )
                },
            )
        }
    }
}
