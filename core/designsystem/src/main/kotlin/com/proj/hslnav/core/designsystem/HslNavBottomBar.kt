package com.proj.hslnav.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * **Helsinki Street Tactile** 3-tab bottom navigation bar (`DESIGN.md` §3):
 * - Crisp `surface` (`#FFFFFF`) background with a `1.5.dp` `borderStrong` (`#14191F`) top border.
 * - Active tab sits inside a tactile pill (`actionSoft` `#DFF3EA` + `1.5.dp` `#14191F` outline,
 *   `actionOnSoft` `#005936` icon and bold label).
 * - Inactive tabs use `inkMuted` (`#5C6670`), preserving `>= 48.dp` accessible touch targets.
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
            HorizontalDivider(
                thickness = HslNavDimens.BorderStrong,
                color = colors.borderStrong,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .height(HslNavDimens.BottomBarContentHeight)
                    .padding(horizontal = HslNavDimens.Space12)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HslNavBottomTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val tint = if (isSelected) colors.actionOnSoft else colors.inkMuted
                    val pillModifier = if (isSelected) {
                        Modifier
                            .clip(CircleShape)
                            .background(colors.actionSoft)
                            .border(
                                width = HslNavDimens.BorderStrong,
                                color = colors.borderStrong,
                                shape = CircleShape,
                            )
                    } else {
                        Modifier
                            .clip(CircleShape)
                            .background(Color.Transparent)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget)
                            .then(pillModifier)
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelectTab(tab) },
                                role = Role.Tab,
                            )
                            .padding(horizontal = HslNavDimens.Space4, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(
                            space = 6.dp,
                            alignment = Alignment.CenterHorizontally,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            modifier = Modifier.size(HslNavDimens.BottomBarIconSize),
                            tint = tint,
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            ),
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
