package com.proj.hslnav.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Single primary CTA button per screen (`#255773` Baltic blue-slate, `#1C445B` pressed, `#FFFFFF`
 * text). Meets `48.dp` minimum touch height with subtle no-bounce press scale (`0.98f`).
 */
@Composable
fun HslNavPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    floatingOverMap: Boolean = false,
    trailingIcon: ImageVector? = null,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) HslNavMotion.PressScale else 1f,
        animationSpec = HslNavMotion.noBounceSpring(),
        label = "HslNavPrimaryButtonScale",
    )
    val targetColor = when {
        !enabled -> colors.surfaceSubtle
        pressed -> colors.accentPressed
        else -> colors.accent
    }
    val containerColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else HslNavMotion.RoutineDurationMs),
        label = "HslNavPrimaryButtonColor",
    )
    val contentColor = if (enabled) colors.onAccent else colors.inkMuted
    val shape = RoundedCornerShape(HslNavDimens.RadiusButton)

    val shadowModifier = if (floatingOverMap && enabled) {
        val shadowTint = colors.inkPrimary.copy(alpha = HslNavDimens.MapFloatShadowAlpha)
        Modifier.shadow(
            elevation = HslNavDimens.MapFloatElevation,
            shape = shape,
            ambientColor = shadowTint,
            spotColor = shadowTint,
        )
    } else {
        Modifier
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(shadowModifier)
            .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget),
        enabled = enabled,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        interactionSource = interactionSource,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = HslNavDimens.Space20, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(HslNavDimens.Space8))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = contentColor,
                )
            }
        }
    }
}

/**
 * Calm neutral secondary pill button (`surfaceSubtle` `#ECEFF2` fill, `inkPrimary` `#141A21` label).
 * Used alongside [HslNavPrimaryButton] (e.g. `Discard` beside `Accept journey`) so only one button
 * per viewport carries the primary accent.
 */
@Composable
fun HslNavSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) HslNavMotion.PressScale else 1f,
        animationSpec = HslNavMotion.noBounceSpring(),
        label = "HslNavSecondaryButtonScale",
    )
    val contentColor = if (enabled) colors.inkPrimary else colors.inkMuted
    val shape = RoundedCornerShape(HslNavDimens.RadiusButton)

    Surface(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget),
        enabled = enabled,
        shape = shape,
        color = colors.surfaceSubtle,
        contentColor = contentColor,
        interactionSource = interactionSource,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = HslNavDimens.Space20, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Nordic Slate checkbox matching Figma `Control / Checkbox` (`node-id=51:1048`):
 * `22.dp` visual box with `6.dp` radius (`accent` filled + `onAccent` check when checked;
 * `surface` fill + `1.8.dp` `undiscoveredPin` border when unchecked).
 *
 * When [onCheckedChange] is provided, wraps the `22.dp` box in an accessible `48.dp × 48.dp`
 * toggleable touch target. Pass `onCheckedChange = null` when the enclosing [HslNavListRow] owns
 * the toggle interaction.
 */
@Composable
fun HslNavCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val durationMs = if (reducedMotion) 0 else HslNavMotion.RoutineDurationMs

    val fillColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.surface,
        animationSpec = tween(durationMillis = durationMs),
        label = "HslNavCheckboxFill",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.undiscoveredPin,
        animationSpec = tween(durationMillis = durationMs),
        label = "HslNavCheckboxBorder",
    )

    val boxShape = RoundedCornerShape(HslNavDimens.RadiusCheckbox)
    val visualBox: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(HslNavDimens.CheckboxVisualSize)
                .clip(boxShape)
                .background(fillColor)
                .border(
                    width = HslNavDimens.CheckboxBorder,
                    color = borderColor,
                    shape = boxShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = HslNavIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = colors.onAccent,
                )
            }
        }
    }

    if (onCheckedChange != null) {
        Box(
            modifier = modifier
                .size(HslNavDimens.MinTouchTarget)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Checkbox,
                    onValueChange = onCheckedChange,
                ),
            contentAlignment = Alignment.Center,
        ) {
            visualBox()
        }
    } else {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            visualBox()
        }
    }
}

/**
 * Slim `4.dp` single-accent progress track (`surfaceSubtle` track + `accent` indicator) matching
 * Figma `01A Explore` Suggested Challenge and `04 Profile` progress meters.
 */
@Composable
fun HslNavProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = HslNavDimens.ProgressTrackHeight,
    animate: Boolean = true,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val clampedProgress = progress.coerceIn(0f, 1f)
    val displayedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = if (animate && !reducedMotion) {
            HslNavMotion.noBounceSpring()
        } else {
            tween(durationMillis = 0)
        },
        label = "HslNavProgressFill",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(colors.surfaceSubtle)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clampedProgress,
                    range = 0f..1f,
                )
            },
    ) {
        if (displayedProgress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = displayedProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.accent),
            )
        }
    }
}

/**
 * Quiet interactive filter chip (`accentSoft` / `accentOnSoft` when selected, neutral `surface`
 * with `1.dp` `hairline` border when unselected). Reserves a `48.dp` accessible vertical hit area.
 */
@Composable
fun HslNavFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = HslNavTheme.colors
    val containerColor = if (selected) colors.accentSoft else colors.surface
    val contentColor = if (selected) colors.accentOnSoft else colors.inkPrimary
    val border = if (selected) null else BorderStroke(HslNavDimens.Hairline, colors.hairline)

    Box(
        modifier = modifier.defaultMinSize(minHeight = HslNavDimens.MinTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = HslNavDimens.Space12, vertical = HslNavDimens.Space8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (leading != null) {
                    leading()
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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
