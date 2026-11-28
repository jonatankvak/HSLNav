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
import androidx.compose.ui.unit.dp

enum class HslNavBottomTab(
    val label: String,
    val icon: ImageVector,
) {
    Explore(label = "Explore", icon = HslNavIcons.Explore),
    Journeys(label = "Journeys", icon = HslNavIcons.Journeys),
    Profile(label = "Profile", icon = HslNavIcons.Profile),
}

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
