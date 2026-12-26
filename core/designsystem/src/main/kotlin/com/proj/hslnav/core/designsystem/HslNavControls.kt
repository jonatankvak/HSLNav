package com.proj.hslnav.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp

/**
 * Street Tactile primary CTA (`DESIGN.md` §3 & §6):
 * - `1.5.dp` solid `borderStrong` (`#14191F`) outline
 * - `3.dp` solid bottom lip (`actionPressed` / `liveLip` / `hairline`) that physically collapses
 *   to `0.dp` on press while the face translates down `3.dp` with tactile haptic click.
 */
@Composable
fun HslNavPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: HslNavButtonVariant = HslNavButtonVariant.Action,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val isPressedActive = pressed && enabled

    val palette = resolveButtonPalette(colors = colors, variant = variant)
    val animatedLipHeightState = animateDpAsState(
        targetValue = if (isPressedActive || !enabled) 0.dp else HslNavDimens.TactileLip,
        animationSpec = buttonLipAnimationSpec(isPressedActive, reducedMotion),
        label = "HslNavPrimaryButtonLip",
    )
    val scaleState = animateFloatAsState(
        targetValue = if (isPressedActive && !reducedMotion) HslNavMotion.PressScale else 1f,
        animationSpec = buttonPressAnimationSpec(isPressedActive),
        label = "HslNavPrimaryButtonScale",
    )
    val faceColorState = animateColorAsState(
        targetValue = palette.resolveFaceColor(
            enabled = enabled,
            pressed = isPressedActive,
            disabled = colors.surfaceSubtle,
        ),
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else HslNavMotion.RoutineDurationMs),
        label = "HslNavPrimaryButtonColor",
    )
    val resolvedContentColor = if (enabled) palette.content else colors.inkMuted
    val outerShape = RoundedCornerShape(HslNavDimens.RadiusButton)
    val innerShape = RoundedCornerShape(HslNavDimens.RadiusButton - HslNavDimens.BorderStrong)

    Box(
        modifier = modifier
            .graphicsLayer {
                val scale = scaleState.value
                scaleX = scale
                scaleY = scale
            }
            .layout { measurable, constraints ->
                // The release spring can overshoot, so clamp lip height to valid padding bounds.
                val lipHeight = animatedLipHeightState.value.coerceIn(0.dp, HslNavDimens.TactileLip)
                val topPx = (HslNavDimens.TactileLip - lipHeight).roundToPx()
                val placeable = measurable.measure(constraints.offset(vertical = -topPx))
                layout(
                    width = placeable.width,
                    height = constraints.constrainHeight(placeable.height + topPx),
                ) {
                    placeable.placeRelative(0, topPx)
                }
            }
            .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget)
            .clip(outerShape)
            .background(if (enabled) palette.lip else colors.surfaceSubtle)
            .border(
                width = HslNavDimens.BorderStrong,
                color = if (enabled) colors.borderStrong else colors.hairline,
                shape = outerShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .layout { measurable, constraints ->
                val lipHeight = animatedLipHeightState.value.coerceIn(0.dp, HslNavDimens.TactileLip)
                val borderPx = HslNavDimens.BorderStrong.roundToPx()
                val bottomPx = (HslNavDimens.BorderStrong + lipHeight).roundToPx()
                val placeable = measurable.measure(
                    constraints.offset(
                        horizontal = -borderPx * 2,
                        vertical = -(borderPx + bottomPx),
                    ),
                )
                layout(
                    width = constraints.constrainWidth(placeable.width + borderPx * 2),
                    height = constraints.constrainHeight(placeable.height + borderPx + bottomPx),
                ) {
                    placeable.placeRelative(borderPx, borderPx)
                }
            },
    ) {
        PrimaryButtonFaceRow(
            text = text,
            faceColorProvider = { faceColorState.value },
            contentColor = resolvedContentColor,
            shape = innerShape,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    }
}

@Composable
private fun PrimaryButtonFaceRow(
    text: String,
    faceColorProvider: () -> Color,
    contentColor: Color,
    shape: RoundedCornerShape,
    leadingIcon: ImageVector?,
    trailingIcon: ImageVector?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget - HslNavDimens.TactileLip)
            .clip(shape)
            .drawBehind { drawRect(faceColorProvider()) }
            .padding(horizontal = HslNavDimens.Space20, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = contentColor,
            )
            Spacer(modifier = Modifier.width(HslNavDimens.Space8))
        }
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

private fun resolveButtonPalette(
    colors: HslNavColors,
    variant: HslNavButtonVariant,
): ButtonPalette = when (variant) {
    HslNavButtonVariant.Action -> ButtonPalette(
        face = colors.action,
        pressedFace = colors.actionPressed,
        lip = colors.actionPressed,
        content = colors.onAction,
    )
    HslNavButtonVariant.Live -> ButtonPalette(
        face = colors.live,
        pressedFace = colors.liveLip,
        lip = colors.liveLip,
        content = colors.onLive,
    )
    HslNavButtonVariant.Surface -> ButtonPalette(
        face = colors.surface,
        pressedFace = colors.surfaceSubtle,
        lip = colors.hairline,
        content = colors.inkPrimary,
    )
}

private fun buttonLipAnimationSpec(
    pressed: Boolean,
    reducedMotion: Boolean,
) = when {
    reducedMotion -> tween<Dp>(durationMillis = 0)
    pressed -> HslNavMotion.tactilePressSpring()
    else -> HslNavMotion.tactileReleaseSpring()
}

private fun buttonPressAnimationSpec(pressed: Boolean) = if (pressed) {
    HslNavMotion.tactilePressSpring<Float>()
} else {
    HslNavMotion.tactileReleaseSpring<Float>()
}

private data class ButtonPalette(
    val face: Color,
    val pressedFace: Color,
    val lip: Color,
    val content: Color,
) {
    fun resolveFaceColor(
        enabled: Boolean,
        pressed: Boolean,
        disabled: Color,
    ): Color = when {
        !enabled -> disabled
        pressed -> pressedFace
        else -> face
    }
}

/** Secondary tactile surface button (e.g., "Retry", "Show all", "Discard"). */
@Composable
fun HslNavSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scaleState = animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) HslNavMotion.PressScale else 1f,
        animationSpec = HslNavMotion.tactilePressSpring(),
        label = "HslNavSecondaryButtonScale",
    )
    val contentColor = if (enabled) colors.inkPrimary else colors.inkMuted
    val shape = RoundedCornerShape(HslNavDimens.RadiusButton)

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = modifier
            .graphicsLayer {
                val scale = scaleState.value
                scaleX = scale
                scaleY = scale
            }
            .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget),
        enabled = enabled,
        shape = shape,
        color = if (pressed && enabled) colors.surfaceSubtle else colors.surface,
        contentColor = contentColor,
        border = BorderStroke(
            width = HslNavDimens.BorderStrong,
            color = if (enabled) colors.borderStrong else colors.hairline,
        ),
        interactionSource = interactionSource,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = HslNavDimens.Space16, vertical = 12.dp),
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
        }
    }
}

/**
 * Reward Gold XP pill (`+10 XP`, `+50 XP`, `+100 XP`) with mandatory Space Grotesk tabular
 * numerals and dark asphalt ink (`10.19:1` solid / `6.24:1` soft).
 */
@Composable
fun HslNavXpPill(
    text: String,
    modifier: Modifier = Modifier,
    soft: Boolean = false,
) {
    val colors = HslNavTheme.colors
    val containerColor = if (soft) colors.rewardSoft else colors.reward
    val contentColor = if (soft) colors.rewardOnSoft else colors.onReward
    val borderColor = if (soft) colors.rewardOnSoft else colors.borderStrong
    val borderWidth = if (soft) HslNavDimens.Hairline else HslNavDimens.BorderStrong

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .border(width = borderWidth, color = borderColor, shape = CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        HslNavTabularText(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                lineHeight = 14.sp,
            ),
            color = contentColor,
            maxLines = 1,
        )
    }
}

/**
 * Checkbox used to keep or drop stops in Journey Review.
 * When interactive ([onCheckedChange] != null), the full `48.dp × 48.dp` touch target is toggleable
 * while the centered visual indicator remains `22.dp × 22.dp`.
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
        targetValue = if (checked) colors.action else colors.surface,
        animationSpec = tween(durationMillis = durationMs),
        label = "HslNavCheckboxFill",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) colors.borderStrong else colors.undiscoveredPin,
        animationSpec = tween(durationMillis = durationMs),
        label = "HslNavCheckboxBorder",
    )

    if (onCheckedChange != null) {
        Box(
            modifier = modifier
                .defaultMinSize(
                    minWidth = HslNavDimens.MinTouchTarget,
                    minHeight = HslNavDimens.MinTouchTarget,
                )
                .clip(CircleShape)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Checkbox,
                    onValueChange = onCheckedChange,
                ),
            contentAlignment = Alignment.Center,
        ) {
            CheckboxVisualBox(
                checked = checked,
                fillColor = fillColor,
                borderColor = borderColor,
                checkTint = colors.onAction,
            )
        }
    } else {
        CheckboxVisualBox(
            checked = checked,
            fillColor = fillColor,
            borderColor = borderColor,
            checkTint = colors.onAction,
            modifier = modifier,
        )
    }
}

@Composable
private fun CheckboxVisualBox(
    checked: Boolean,
    fillColor: Color,
    borderColor: Color,
    checkTint: Color,
    modifier: Modifier = Modifier,
) {
    val boxShape = RoundedCornerShape(HslNavDimens.RadiusCheckbox)
    Box(
        modifier = modifier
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
                tint = checkTint,
            )
        }
    }
}

/**
 * Tactile progress bar with warm stone track, crisp ink outline, and customizable fill color
 * (`action` Tram Green or `reward` Gold). [progress] is clamped to `0..1` and animated in the draw
 * phase to avoid per-frame recomposition.
 */
@Composable
fun HslNavProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = HslNavDimens.ProgressTrackHeight,
    fillColor: Color = HslNavTheme.colors.action,
    animate: Boolean = true,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val clampedProgress = progress.coerceIn(0f, 1f)
    val displayedProgressState = animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = if (animate && !reducedMotion) {
            HslNavMotion.snappyTransitionSpring()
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
            .drawBehind {
                val fraction = displayedProgressState.value.coerceIn(0f, 1f)
                if (fraction > 0f) {
                    val radius = size.height / 2f
                    drawRoundRect(
                        color = fillColor,
                        size = Size(width = size.width * fraction, height = size.height),
                        cornerRadius = CornerRadius(x = radius, y = radius),
                    )
                }
            }
            .border(width = HslNavDimens.Hairline, color = colors.borderStrong, shape = CircleShape)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clampedProgress,
                    range = 0f..1f,
                )
            },
    )
}

/**
 * Authentic HSL transport-mode filter chip (`DESIGN.md` §2.3 & §7.1):
 * - Inactive: crisp white `surface` with `1.5.dp` `#14191F` border and a colored mode dot.
 * - Active: solid HSL mode color fill (or `inkPrimary` for `All`) with `2.dp` tactile bottom lip
 *   shadow and mandatory WCAG ink contrast (dark `#14191F` on Metro/Ferry, white on Tram/Bus/Rail).
 */
@Composable
fun HslNavFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    modeTone: HslNavModeTone? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = LocalHapticFeedback.current
    val modeColors = modeTone?.let(colors::modeColors)

    val targetContainer = when {
        !selected -> colors.surface
        modeColors != null -> modeColors.fill
        else -> colors.inkPrimary
    }
    val targetContent = when {
        !selected -> colors.inkPrimary
        modeColors != null -> modeColors.onFill
        else -> colors.onAction
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else HslNavMotion.ChipFillDurationMs),
        label = "HslNavFilterChipContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else HslNavMotion.ChipFillDurationMs),
        label = "HslNavFilterChipContent",
    )
    val shadowModifier = if (selected) {
        Modifier.tactileOffsetShadow(
            offsetY = HslNavDimens.TactileChipLip,
            cornerRadius = HslNavDimens.RadiusPill,
            color = colors.borderStrong,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = HslNavDimens.MinTouchTarget, minHeight = HslNavDimens.MinTouchTarget)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .padding(bottom = if (selected) HslNavDimens.TactileChipLip else 0.dp)
                .then(shadowModifier),
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(HslNavDimens.BorderStrong, colors.borderStrong),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (leading != null) {
                    leading()
                } else if (!selected && modeColors != null) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(modeColors.fill)
                            .border(width = HslNavDimens.Hairline, color = colors.borderStrong, shape = CircleShape),
                    )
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
