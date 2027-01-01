package com.helstop.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.helstop.core.model.TransitMode

/**
 * The route of one ride on its mode color. It says what is known: *?* when only the [mode] is, and a
 * path icon when not even that is.
 *
 * Like all badges here, it is hidden from accessibility services, so the text beside it must name the
 * ride. Its text does not grow with the font scale, because the badge does not either.
 */
@Composable
fun HelStopRouteBadge(
    mode: TransitMode?,
    routeName: String?,
    modifier: Modifier = Modifier,
    size: HelStopBadgeSize = HelStopBadgeSize.Large,
) {
    if (mode == null) {
        HelStopIconBadge(icon = HelStopIcons.Path, modifier = modifier, size = size)
        return
    }
    val modeColors = HelStopTheme.colors.modeColors(mode)
    BadgeBox(size = size, color = modeColors.fill, modifier = modifier) {
        BadgeText(text = routeName?.ifBlank { null } ?: "?", color = modeColors.onFill, size = size)
    }
}

/** Short [text], such as *+2*. */
@Composable
fun HelStopTextBadge(
    text: String,
    modifier: Modifier = Modifier,
    size: HelStopBadgeSize = HelStopBadgeSize.Large,
    containerColor: Color = HelStopTheme.colors.surfaceSubtle,
    contentColor: Color = HelStopTheme.colors.inkPrimary,
) {
    BadgeBox(size = size, color = containerColor, modifier = modifier) {
        BadgeText(text = text, color = contentColor, size = size)
    }
}

@Composable
fun HelStopIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: HelStopBadgeSize = HelStopBadgeSize.Large,
    containerColor: Color = HelStopTheme.colors.surfaceSubtle,
    contentColor: Color = HelStopTheme.colors.inkPrimary,
) {
    BadgeBox(size = size, color = containerColor, modifier = modifier) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(size.iconSize),
        )
    }
}

@Composable
private fun BadgeBox(
    size: HelStopBadgeSize,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(size.radius)
    Box(
        modifier = modifier
            .size(size.side)
            .background(color, shape)
            .border(HelStopDimens.BorderStrong, HelStopTheme.colors.borderStrong, shape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Long route names, such as *1061N*, get smaller until they fit. */
@Composable
private fun BadgeText(text: String, color: Color, size: HelStopBadgeSize) {
    val (smallest, largest) = with(LocalDensity.current) { MinTextSize.toSp() to size.textSize.toSp() }
    BasicText(
        text = text,
        style = TextStyle(
            color = color,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = largest,
        ),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = smallest, maxFontSize = largest),
        modifier = Modifier
            .fillMaxSize()
            .padding(HelStopDimens.BorderStrong + 1.dp)
            .wrapContentSize(),
    )
}

private val MinTextSize = 6.dp
