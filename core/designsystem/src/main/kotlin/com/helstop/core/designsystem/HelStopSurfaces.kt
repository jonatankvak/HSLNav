package com.helstop.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.helstop.core.model.TransitMode

/** The status bar fade ends slightly below the status bar for legible system icons. */
private const val STATUS_BAR_PROTECTION_RATIO = 1.2f

/**
 * Fades out edge-to-edge scrolling content behind the status bar so the system clock and icons
 * stay legible. [visible] is read in the draw phase to avoid recomposition during scrolling.
 */
@Composable
fun Modifier.statusBarProtection(
    color: Color,
    visible: () -> Boolean = { true },
): Modifier {
    val statusBars = WindowInsets.statusBars
    return drawWithCache {
        val height = statusBars.getTop(this) * STATUS_BAR_PROTECTION_RATIO
        val brush = if (height > 0f) {
            Brush.verticalGradient(
                0f to color,
                1f / STATUS_BAR_PROTECTION_RATIO to color.copy(alpha = 0.8f),
                1f to Color.Transparent,
                endY = height,
            )
        } else {
            null
        }
        onDrawWithContent {
            drawContent()
            if (brush != null && visible()) {
                drawRect(brush = brush, size = size.copy(height = height))
            }
        }
    }
}

/**
 * Draws a crisp, zero-blur **Street Tactile** bottom offset shadow (`3.dp` for floating cards,
 * `2.dp` for active chips/stamps) in solid asphalt ink (`#14191F`).
 */
internal fun Modifier.tactileOffsetShadow(
    offsetY: Dp,
    cornerRadius: Dp,
    color: Color,
): Modifier = drawBehind {
    val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
    drawRoundRect(
        color = color,
        topLeft = Offset(x = 0f, y = offsetY.toPx()),
        size = size,
        cornerRadius = CornerRadius(x = radiusPx, y = radiusPx),
    )
}

/**
 * Crisp Street Tactile card with a `1.5.dp` asphalt ink outline (`borderStrong`). When
 * [floatingOverMap] is `true`, adds a `3.dp` solid bottom offset shadow for sunlit poster
 * crispness over the Helsinki map. Never nest bordered cards inside sheets or lists.
 */
@Composable
fun HelStopSurfaceCard(
    modifier: Modifier = Modifier,
    containerColor: Color = HelStopTheme.colors.surface,
    borderColor: Color = HelStopTheme.colors.borderStrong,
    floatingOverMap: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = HelStopDimens.Space16,
        vertical = HelStopDimens.Space16,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = HelStopTheme.colors
    val shadowModifier = if (floatingOverMap) {
        Modifier.tactileOffsetShadow(
            offsetY = HelStopDimens.TactileLip,
            cornerRadius = HelStopDimens.RadiusCard,
            color = colors.borderStrong,
        )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .padding(bottom = if (floatingOverMap) HelStopDimens.TactileLip else 0.dp)
            .then(shadowModifier),
        shape = RoundedCornerShape(HelStopDimens.RadiusCard),
        color = containerColor,
        contentColor = colors.inkPrimary,
        border = BorderStroke(HelStopDimens.BorderStrong, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

/**
 * The next **Suggested Challenge** at the end of the Reward Reveal: a [HelStopSurfaceCard] with a left vertical Tram
 * Green stripe and a Gold XP reward pill. On Explore, the Explore Panel shows it instead.
 */
@Composable
fun HelStopChallengeCard(
    eyebrow: String,
    title: String,
    subtitle: String,
    xpRewardLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val modeColors = colors.modeColors(TransitMode.TRAM)

    HelStopSurfaceCard(
        modifier = modifier,
        floatingOverMap = true,
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(HelStopDimens.ChallengeStripeWidth)
                    .fillMaxHeight()
                    .background(modeColors.fill),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.labelSmall,
                        color = modeColors.onSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(HelStopDimens.Space8))
                    HelStopXpPill(text = xpRewardLabel)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HelStopTabularText(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun HelStopHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = HelStopDimens.Hairline,
        color = HelStopTheme.colors.hairline,
    )
}

/**
 * Quiet full-width list row separated by `1.dp` hairline dividers (never nested bordered cards).
 * Titles and subtitles are ellipsized after [maxLines], since Helsinki stop names can be long.
 */
@Composable
fun HelStopListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    maxLines: Int = 1,
    selected: Boolean? = null,
    showTopDivider: Boolean = false,
    showBottomDivider: Boolean = false,
    dividerStartIndent: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(vertical = 12.dp),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = HelStopTheme.colors
    val interactionModifier = when {
        onClick != null && selected != null -> Modifier.selectable(
            selected = selected,
            onClick = onClick,
            role = Role.Button,
        )
        onClick != null -> Modifier.clickable(role = Role.Button, onClick = onClick)
        selected != null -> Modifier.semantics { this.selected = selected }
        else -> Modifier
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(interactionModifier),
    ) {
        if (showTopDivider) {
            HelStopHairlineDivider(startIndent = dividerStartIndent)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HelStopDimens.MinTouchTarget)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    leading()
                    Spacer(modifier = Modifier.width(HelStopDimens.Space12))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.inkPrimary,
                        maxLines = maxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Normal,
                            ),
                            color = colors.inkMuted,
                            maxLines = maxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(HelStopDimens.Space12))
                trailing()
            }
        }
        if (showBottomDivider) {
            HelStopHairlineDivider(startIndent = dividerStartIndent)
        }
    }
}
