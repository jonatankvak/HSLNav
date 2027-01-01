package com.helstop.core.designsystem

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

private val RowMinHeight = 56.dp
private val RowVerticalPadding = 9.dp
private val RowIconSize = 18.dp
private val SwitchWidth = 50.dp
private val SwitchHeight = 30.dp
private val SwitchThumbSize = 18.dp
private val SwitchThumbInset = 6.dp

/**
 * A flat row that opens something (`DESIGN.md` §7.4). The text wraps and is never shortened.
 *
 * @param isError shows [subtitle] as a problem and has TalkBack read it when it appears.
 */
@Composable
fun HelStopSettingRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector = HelStopIcons.CaretRight,
) {
    val colors = HelStopTheme.colors
    SettingRowLayout(
        title = title,
        titleColor = if (enabled) colors.inkPrimary else colors.inkMuted,
        modifier = modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        subtitle = subtitle?.let { text ->
            {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) colors.liveOnSoft else colors.inkSecondary,
                    modifier = if (isError) {
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    } else {
                        Modifier
                    },
                )
            }
        },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(RowIconSize),
            tint = colors.inkMuted,
        )
    }
}

/**
 * A switch with its whole row as the touch target (`DESIGN.md` §3). The row says *On* or *Off*, so
 * color is never the only sign. [onCheckedChange] only asks: the switch moves when [checked] does.
 */
@Composable
fun HelStopSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    SettingRowLayout(
        title = title,
        titleColor = colors.inkPrimary,
        modifier = modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        subtitle = {
            Text(
                text = if (checked) "On" else "Off",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
                // TalkBack already says the state of the switch.
                modifier = Modifier.clearAndSetSemantics {},
            )
        },
    ) {
        SwitchTrack(checked = checked)
    }
}

@Composable
private fun SwitchTrack(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val thumbX by animateDpAsState(
        targetValue = if (checked) SwitchWidth - SwitchThumbSize - SwitchThumbInset else SwitchThumbInset,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else HelStopMotion.RoutineDurationMs),
        label = "HelStopSwitchThumb",
    )
    Box(
        modifier = modifier
            .size(width = SwitchWidth, height = SwitchHeight)
            .background(if (checked) colors.action else colors.surfaceSubtle, CircleShape)
            .border(HelStopDimens.BorderStrong, colors.borderStrong, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(x = thumbX.roundToPx(), y = 0) }
                .size(SwitchThumbSize)
                .background(if (checked) colors.onAction else colors.inkSecondary, CircleShape),
        )
    }
}

@Composable
private fun SettingRowLayout(
    title: String,
    titleColor: Color,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RowMinHeight)
                .padding(vertical = RowVerticalPadding),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = titleColor)
                subtitle?.invoke()
            }
            trailing()
        }
        HelStopHairlineDivider()
    }
}
