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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The one accent-filled action on a screen (e.g. "Start journey", "Accept journey"). Pair any
 * other actions on the same screen with [HslNavSecondaryButton].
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

/** Neutral grey action shown next to [HslNavPrimaryButton], e.g. "Discard". */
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

    Surface(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget),
        enabled = enabled,
        shape = RoundedCornerShape(HslNavDimens.RadiusButton),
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
 * Checkbox used to keep or drop stops in Journey Review.
 *
 * @param onCheckedChange pass `null` when the surrounding row handles the tap; otherwise the
 * checkbox gets its own 48 dp touch target.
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

    val toggleModifier = if (onCheckedChange != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
    } else {
        Modifier
    }
    val boxShape = RoundedCornerShape(HslNavDimens.RadiusCheckbox)

    Box(
        modifier = modifier
            .then(toggleModifier)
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

/** Thin 4 dp progress bar for challenge and territory progress. [progress] is clamped to 0..1. */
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

/** Selectable chip for transport-mode filters. */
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

    Surface(
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize(),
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
