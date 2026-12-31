package com.helstop.app.navigation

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopTheme

/** Above this font scale the label no longer fits beside the icon on a small phone, so it goes below. */
private const val MAX_FONT_SCALE_BESIDE_ICON = 1.15f

/** The label shrinks to this at most, and only when it does not fit on the narrowest screens. */
private val MinLabelSize = 9.sp

/**
 * **Helsinki Street Tactile** 3-tab bottom navigation bar (`DESIGN.md` §3):
 * - Crisp `surface` (`#FFFFFF`) background with a `1.5.dp` `borderStrong` (`#14191F`) top border.
 * - Active tab sits inside a tactile pill (`actionSoft` `#DFF3EA` + `1.5.dp` `#14191F` outline,
 *   `actionOnSoft` `#005936` icon and bold label).
 * - Inactive tabs use `inkMuted` (`#5C6670`), preserving `>= 48.dp` accessible touch targets.
 */
@Composable
internal fun HelStopBottomBar(
    selectedTab: TopLevelDestination,
    onSelectTab: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val isStacked = LocalDensity.current.fontScale > MAX_FONT_SCALE_BESIDE_ICON
    val insets = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
        contentColor = colors.inkPrimary,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column {
            HorizontalDivider(
                thickness = HelStopDimens.BorderStrong,
                color = colors.borderStrong,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(insets)
                    .heightIn(min = HelStopDimens.BottomBarContentHeight)
                    .padding(
                        horizontal = if (isStacked) HelStopDimens.Space4 else HelStopDimens.Space12,
                        vertical = HelStopDimens.Space4,
                    )
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(
                    if (isStacked) HelStopDimens.Space4 else HelStopDimens.Space8,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopLevelDestination.entries.forEach { tab ->
                    BottomBarTab(
                        tab = tab,
                        isSelected = tab == selectedTab,
                        isStacked = isStacked,
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBarTab(
    tab: TopLevelDestination,
    isSelected: Boolean,
    isStacked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val tint = if (isSelected) colors.actionOnSoft else colors.inkMuted
    // A stacked label is wide enough to touch the round ends of the pill.
    val shape = if (isStacked) RoundedCornerShape(HelStopDimens.RadiusCard) else CircleShape
    val pillModifier = if (isSelected) {
        Modifier
            .background(colors.actionSoft)
            .border(width = HelStopDimens.BorderStrong, color = colors.borderStrong, shape = shape)
    } else {
        Modifier
    }
    val tabModifier = modifier
        .defaultMinSize(minHeight = HelStopDimens.MinTouchTarget)
        .clip(shape)
        .then(pillModifier)
        .selectable(selected = isSelected, onClick = onClick, role = Role.Tab)
        .padding(horizontal = HelStopDimens.Space4, vertical = if (isStacked) HelStopDimens.Space4 else 10.dp)
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
    )
    val content = @Composable {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            modifier = Modifier.size(HelStopDimens.BottomBarIconSize),
            tint = tint,
        )
        Text(
            text = tab.label,
            style = labelStyle,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = if (isStacked) {
                TextAutoSize.StepBased(minFontSize = MinLabelSize, maxFontSize = labelStyle.fontSize)
            } else {
                null
            },
        )
    }
    if (isStacked) {
        Column(
            modifier = tabModifier,
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content() }
    } else {
        Row(
            modifier = tabModifier,
            horizontalArrangement = Arrangement.spacedBy(space = 6.dp, alignment = Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}
