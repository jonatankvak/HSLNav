package com.proj.hslnav.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Primary top-level destinations for HSLNav's v1 Showcase navigation bar.
 */
enum class HslNavBottomTab(
    val label: String,
    val icon: ImageVector,
) {
    Explore(label = "Explore", icon = HslNavIcons.Explore),
    Journeys(label = "Journeys", icon = HslNavIcons.Journeys),
    Profile(label = "Profile", icon = HslNavIcons.Profile),
}

/**
 * Calm flat 3-tab bottom navigation bar (`Explore`, `Journeys`, `Profile`) matching Figma
 * `Nav / Bottom Bar` (`node-id=51:1043`):
 * - `surface` (`#FFFFFF`) fill with a crisp `1.dp` top `hairline` (`#DCE2E8`) divider
 * - Zero Material 3 active container pill
 * - Selected tab uses `accent` (`#255773`) + Bold; inactive tabs use `inkMuted` (`#647281`) + Medium
 * - Edge-to-edge safe via [navigationBarsPadding] and `48.dp` minimum tab touch height
 */
@Composable
fun HslNavBottomBar(
    selectedTab: HslNavBottomTab,
    onSelectTab: (HslNavBottomTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
        contentColor = colors.inkPrimary,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HslNavHairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HslNavDimens.BottomBarContentHeight)
                    .padding(horizontal = HslNavDimens.Space24)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HslNavBottomTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val tint = if (isSelected) colors.accent else colors.inkMuted
                    val labelStyle = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )

                    Column(
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = 88.dp,
                                minHeight = HslNavDimens.MinTouchTarget,
                            )
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelectTab(tab) },
                                role = Role.Tab,
                            )
                            .padding(horizontal = HslNavDimens.Space8, vertical = HslNavDimens.Space4),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(
                            space = HslNavDimens.Space4,
                            alignment = Alignment.CenterVertically,
                        ),
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            modifier = Modifier.size(HslNavDimens.BottomBarIconSize),
                            tint = tint,
                        )
                        Text(
                            text = tab.label,
                            style = labelStyle,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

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
