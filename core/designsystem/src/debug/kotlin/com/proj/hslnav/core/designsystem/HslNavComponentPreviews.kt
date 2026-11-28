package com.proj.hslnav.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview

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

@Preview(showBackground = true, backgroundColor = 0xFFF4F6F8)
@Composable
private fun HslNavControlsPreview() {
    HslNavTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HslNavDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
        ) {
            HslNavProgressBar(progress = 0.34f)
            Row(horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
                HslNavCheckbox(checked = true, onCheckedChange = {})
                HslNavCheckbox(checked = false, onCheckedChange = {})
                HslNavFilterChip(label = "Metro", selected = true, onClick = {})
                HslNavFilterChip(label = "Tram", selected = false, onClick = {})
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

@Preview(showBackground = true, backgroundColor = 0xFFF2F3F0)
@Composable
private fun HslNavMapChromePreview() {
    HslNavTheme {
        Column(
            modifier = Modifier.padding(HslNavDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
        ) {
            HslNavMapOverlayPill {
                Box(
                    modifier = Modifier
                        .size(HslNavDimens.LiveDotSize)
                        .clip(CircleShape)
                        .background(HslNavTheme.colors.accent),
                )
                Text(
                    text = "Central Helsinki",
                    style = MaterialTheme.typography.titleSmall,
                    color = HslNavTheme.colors.inkPrimary,
                )
                HslNavTabularText(
                    text = "9 / 16",
                    style = MaterialTheme.typography.labelMedium,
                    color = HslNavTheme.colors.inkMuted,
                )
            }
            HslNavLiveRecordingPill(elapsedText = "06:42")
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF4F6F8)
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
                title = "Hakaniemi",
                subtitle = "Station · Kallio & Sörnäinen",
                leading = { HslNavCheckbox(checked = true, onCheckedChange = null) },
                trailing = {
                    HslNavTabularText(
                        text = "New · +10 XP",
                        style = MaterialTheme.typography.labelMedium,
                        color = HslNavTheme.colors.accentOnSoft,
                    )
                },
            )
            HslNavListRow(
                title = "Kallion virastotalo",
                subtitle = "Stop · Excluded",
                muted = true,
                showTopDivider = true,
                leading = { HslNavCheckbox(checked = false, onCheckedChange = null) },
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
