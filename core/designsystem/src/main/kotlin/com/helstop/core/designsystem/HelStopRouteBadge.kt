package com.helstop.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helstop.core.model.TransitMode

/** The size of a badge beside a title and its text. */
val HelStopBadgeSize: Dp = 44.dp

/** The size of a badge inside a button. */
val HelStopSmallBadgeSize: Dp = 32.dp

/**
 * The route number on the color of its Transport Mode, such as 3, M1, or 550. Without a [routeName] it
 * shows the letter of the mode. It is hidden from accessibility services, so the text beside it must name
 * the vehicle.
 */
@Composable
fun HelStopRouteBadge(
    mode: TransitMode,
    routeName: String?,
    modifier: Modifier = Modifier,
    size: Dp = HelStopBadgeSize,
) {
    val modeColors = HelStopTheme.colors.modeColors(mode)
    HelStopTextBadge(
        text = routeName?.takeIf(String::isNotBlank) ?: mode.badgeCode,
        containerColor = modeColors.fill,
        contentColor = modeColors.onFill,
        modifier = modifier,
        size = size,
    )
}

/** A badge with a few characters. They shrink to fit, and do not grow with the font size. */
@Composable
fun HelStopTextBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = HelStopBadgeSize,
) {
    HelStopBadge(containerColor = containerColor, modifier = modifier, size = size) {
        val fontSize = with(LocalDensity.current) { (size / 2).toSp() }
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = BadgeTextPadding),
            color = contentColor,
            style = TextStyle(fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = fontSize),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = MinBadgeTextSize, maxFontSize = fontSize),
        )
    }
}

/** Square with an ink border around an icon or a few characters. It is hidden from accessibility services. */
@Composable
fun HelStopBadge(
    containerColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = HelStopBadgeSize,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(size * BADGE_CORNER_SHARE)
    Box(
        modifier = modifier
            .size(size)
            .background(containerColor, shape)
            .border(HelStopDimens.BorderStrong, HelStopTheme.colors.borderStrong, shape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** `12dp` at the normal size. */
private const val BADGE_CORNER_SHARE = 12f / 44f
private val BadgeTextPadding = 3.dp
private val MinBadgeTextSize = 7.sp
