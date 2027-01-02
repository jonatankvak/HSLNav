package com.helstop.core.designsystem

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.helstop.core.model.TransitMode

/**
 * Street Tactile primary CTA (`DESIGN.md` §3 & §6):
 * - `1.5.dp` solid `borderStrong` (`#14191F`) outline
 * - `3.dp` solid bottom lip (`actionPressed`) that physically collapses
 *   to `0.dp` on press while the face translates down `3.dp` with tactile haptic click.
 *
 * @param isQuiet `surface` instead of green, for an action that is possible but not what is needed now.
 */
@Composable
fun HelStopPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = null,
    maxLines: Int = 1,
    isQuiet: Boolean = false,
) {
    val colors = HelStopTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val isPressedActive = pressed && enabled

    val palette = primaryButtonPalette(colors, isQuiet)
    val animatedLipHeightState = animateDpAsState(
        targetValue = if (isPressedActive || !enabled) 0.dp else HelStopDimens.TactileLip,
        animationSpec = buttonLipAnimationSpec(isPressedActive, reducedMotion),
        label = "HelStopPrimaryButtonLip",
    )
    val scaleState = animateFloatAsState(
        targetValue = if (isPressedActive && !reducedMotion) HelStopMotion.PressScale else 1f,
        animationSpec = buttonPressAnimationSpec(isPressedActive),
        label = "HelStopPrimaryButtonScale",
    )
    val faceColorState = animateColorAsState(
        targetValue = palette.resolveFaceColor(
            enabled = enabled,
            pressed = isPressedActive,
            disabled = colors.surfaceSubtle,
        ),
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else HelStopMotion.RoutineDurationMs),
        label = "HelStopPrimaryButtonColor",
    )
    val resolvedContentColor = if (enabled) palette.content else colors.inkMuted
    val outerShape = RoundedCornerShape(HelStopDimens.RadiusButton)
    val innerShape = RoundedCornerShape(HelStopDimens.RadiusButton - HelStopDimens.BorderStrong)

    Box(
        modifier = modifier
            .graphicsLayer {
                val scale = scaleState.value
                scaleX = scale
                scaleY = scale
            }
            .layout { measurable, constraints ->
                // The release spring can overshoot, so clamp lip height to valid padding bounds.
                val lipHeight = animatedLipHeightState.value.coerceIn(0.dp, HelStopDimens.TactileLip)
                val topPx = (HelStopDimens.TactileLip - lipHeight).roundToPx()
                val placeable = measurable.measure(constraints.offset(vertical = -topPx))
                layout(
                    width = placeable.width,
                    height = constraints.constrainHeight(placeable.height + topPx),
                ) {
                    placeable.placeRelative(0, topPx)
                }
            }
            .defaultMinSize(minHeight = HelStopDimens.MinTouchTarget)
            .clip(outerShape)
            .background(if (enabled) palette.lip else colors.surfaceSubtle)
            .border(
                width = HelStopDimens.BorderStrong,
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
                val lipHeight = animatedLipHeightState.value.coerceIn(0.dp, HelStopDimens.TactileLip)
                val borderPx = HelStopDimens.BorderStrong.roundToPx()
                // Rounded together with the top, so that the button keeps its height during a press.
                val topPx = (HelStopDimens.TactileLip - lipHeight).roundToPx()
                val bottomPx = (HelStopDimens.BorderStrong + HelStopDimens.TactileLip).roundToPx() - topPx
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
            trailingIcon = trailingIcon,
            maxLines = maxLines,
        )
    }
}

@Composable
private fun PrimaryButtonFaceRow(
    text: String,
    faceColorProvider: () -> Color,
    contentColor: Color,
    shape: RoundedCornerShape,
    trailingIcon: ImageVector?,
    maxLines: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = HelStopDimens.MinTouchTarget - HelStopDimens.TactileLip)
            .clip(shape)
            .drawBehind { drawRect(faceColorProvider()) }
            .padding(horizontal = HelStopDimens.Space20, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(HelStopDimens.Space8))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = contentColor,
            )
        }
    }
}

private fun primaryButtonPalette(colors: HelStopColors, isQuiet: Boolean) = if (isQuiet) {
    ButtonPalette(
        face = colors.surface,
        pressedFace = colors.surfaceSubtle,
        lip = colors.hairline,
        content = colors.inkPrimary,
    )
} else {
    ButtonPalette(
        face = colors.action,
        pressedFace = colors.actionPressed,
        lip = colors.actionPressed,
        content = colors.onAction,
    )
}

private fun buttonLipAnimationSpec(
    pressed: Boolean,
    reducedMotion: Boolean,
) = when {
    reducedMotion -> tween<Dp>(durationMillis = 0)
    pressed -> HelStopMotion.tactilePressSpring()
    else -> HelStopMotion.tactileReleaseSpring()
}

private fun buttonPressAnimationSpec(pressed: Boolean) = if (pressed) {
    HelStopMotion.tactilePressSpring<Float>()
} else {
    HelStopMotion.tactileReleaseSpring<Float>()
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

/**
 * Secondary tactile surface button (e.g., "Retry", "Show all", "Discard").
 *
 * @param isDestructive true when it throws something away.
 */
@Composable
fun HelStopSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    maxLines: Int = 1,
    isDestructive: Boolean = false,
) {
    val colors = HelStopTheme.colors
    HelStopSecondaryButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> colors.inkMuted
                isDestructive -> colors.liveOnSoft
                else -> colors.inkPrimary
            },
            textAlign = TextAlign.Center,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** [HelStopSecondaryButton] with more than a label. The [content] is centered. */
@Composable
fun HelStopSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = HelStopDimens.Space16, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val colors = HelStopTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scaleState = animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) HelStopMotion.PressScale else 1f,
        animationSpec = HelStopMotion.tactilePressSpring(),
        label = "HelStopSecondaryButtonScale",
    )
    val shape = RoundedCornerShape(HelStopDimens.RadiusButton)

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
            .defaultMinSize(minHeight = HelStopDimens.MinTouchTarget),
        enabled = enabled,
        shape = shape,
        color = if (pressed && enabled) colors.surfaceSubtle else colors.surface,
        contentColor = if (enabled) colors.inkPrimary else colors.inkMuted,
        border = BorderStroke(
            width = HelStopDimens.BorderStrong,
            color = if (enabled) colors.borderStrong else colors.hairline,
        ),
        interactionSource = interactionSource,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

/**
 * Reward Gold XP pill (`+10 XP`, `+50 XP`, `+100 XP`) with mandatory Space Grotesk tabular
 * numerals and dark asphalt ink (`10.19:1` solid / `6.24:1` soft).
 */
@Composable
fun HelStopXpPill(
    text: String,
    modifier: Modifier = Modifier,
    soft: Boolean = false,
) {
    val colors = HelStopTheme.colors
    val containerColor = if (soft) colors.rewardSoft else colors.reward
    val contentColor = if (soft) colors.rewardOnSoft else colors.onReward

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .border(width = HelStopDimens.BorderStrong, color = colors.borderStrong, shape = CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        HelStopTabularText(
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
 * Tactile progress bar with warm stone track, crisp ink outline, and customizable fill color
 * (`action` Tram Green or `reward` Gold). [progress] is clamped to `0..1` and animated in the draw
 * phase to avoid per-frame recomposition.
 *
 * @param mark where an ink line marks a smaller goal on the way, such as the **Territory Milestone**, in `0..1`. The
 * text beside the bar must say what it is for TalkBack.
 * @param progressProvider optional draw-phase fraction in `0..1` used when an external animation already drives
 * progress smoothly, avoiding double-animation and recomposition while keeping [progress] for accessibility semantics.
 * @param highlightSweep optional draw-phase fraction in `0..1` that sweeps a bright sheen across the filled bar
 * during celebratory progress updates (`DESIGN.md` §6.1).
 */
@Composable
fun HelStopProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = HelStopDimens.ProgressTrackHeight,
    fillColor: Color = HelStopTheme.colors.action,
    mark: Float? = null,
    progressProvider: (() -> Float)? = null,
    highlightSweep: (() -> Float?)? = null,
) {
    val colors = HelStopTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val clampedProgress = progress.coerceIn(0f, 1f)
    val displayedProgressState = if (progressProvider == null) {
        animateFloatAsState(
            targetValue = clampedProgress,
            animationSpec = if (reducedMotion) {
                tween(durationMillis = 0)
            } else {
                HelStopMotion.snappyTransitionSpring()
            },
            label = "HelStopProgressFill",
        )
    } else {
        null
    }
    val sweepColors = remember(colors.surface) {
        listOf(
            Color.Transparent,
            colors.surface.copy(alpha = 0.65f),
            Color.Transparent,
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(colors.surfaceSubtle)
            .drawBehind {
                val rawFraction = progressProvider?.invoke() ?: displayedProgressState?.value ?: clampedProgress
                val fraction = rawFraction.coerceIn(0f, 1f)
                if (fraction > 0f) {
                    val fillWidth = size.width * fraction
                    val radius = size.height / 2f
                    drawRoundRect(
                        color = fillColor,
                        size = Size(width = fillWidth, height = size.height),
                        cornerRadius = CornerRadius(x = radius, y = radius),
                    )
                    val sweep = highlightSweep?.invoke()?.takeIf { !reducedMotion }
                    if (sweep != null) {
                        val bandWidth = (size.width * 0.35f).coerceAtLeast(size.height * 2f)
                        val center = (fillWidth + bandWidth) * sweep - bandWidth / 2f
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = sweepColors,
                                startX = center - bandWidth / 2f,
                                endX = center + bandWidth / 2f,
                            ),
                            size = Size(width = fillWidth, height = size.height),
                            cornerRadius = CornerRadius(x = radius, y = radius),
                        )
                    }
                }
                if (mark != null) {
                    val markWidth = HelStopDimens.BorderStrong.toPx()
                    drawRect(
                        color = colors.borderStrong,
                        topLeft = Offset(x = minOf(size.width * mark, size.width - markWidth), y = 0f),
                        size = Size(width = markWidth, height = size.height),
                    )
                }
            }
            .border(width = HelStopDimens.Hairline, color = colors.borderStrong, shape = CircleShape)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clampedProgress,
                    range = 0f..1f,
                )
            },
    )
}

/**
 * Progress ring with *5/8* in its center, for the goal in the Explore Panel. The text beside it must
 * say what is counted.
 */
@Composable
fun HelStopProgressRing(
    currentCount: Int,
    targetCount: Int,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val displayedProgressState = animateFloatAsState(
        targetValue = if (targetCount > 0) (currentCount.toFloat() / targetCount).coerceIn(0f, 1f) else 1f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            HelStopMotion.snappyTransitionSpring()
        },
        label = "HelStopProgressRing",
    )
    Box(
        modifier = modifier
            .size(HelStopDimens.PanelBadgeSize)
            .clearAndSetSemantics { contentDescription = "$currentCount of $targetCount" }
            .drawBehind {
                val stroke = Stroke(width = HelStopDimens.ProgressRingStroke.toPx(), cap = StrokeCap.Round)
                val inset = stroke.width / 2 + RingMargin.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(colors.surfaceSubtle, 0f, 360f, false, Offset(inset, inset), arcSize, style = stroke)
                val sweep = 360f * displayedProgressState.value.coerceIn(0f, 1f)
                // A round cap would leave a dot at no progress.
                if (sweep > 0f) {
                    drawArc(colors.action, -90f, sweep, false, Offset(inset, inset), arcSize, style = stroke)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        HelStopTabularText(
            text = "$currentCount/$targetCount",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.inkPrimary,
            maxLines = 1,
        )
    }
}

/** The ring's outer edge is `1.dp` inside the badge size it shares with the other panel badges. */
private val RingMargin = 1.dp

/**
 * Authentic HSL transport-mode filter chip (`DESIGN.md` §2.3 & §7.1):
 * - Inactive: crisp white `surface` with `1.5.dp` `#14191F` border and a colored mode dot.
 * - Active: solid HSL mode color fill (or `inkPrimary` for `All`) with `2.dp` tactile bottom lip
 *   shadow and mandatory WCAG ink contrast (dark `#14191F` on Metro/Ferry, white on Tram/Bus/Rail).
 */
@Composable
fun HelStopFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    mode: TransitMode? = null,
) {
    val colors = HelStopTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = LocalHapticFeedback.current
    val modeColors = mode?.let(colors::modeColors)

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
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else HelStopMotion.ChipFillDurationMs),
        label = "HelStopFilterChipContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else HelStopMotion.ChipFillDurationMs),
        label = "HelStopFilterChipContent",
    )
    val shadowModifier = if (selected) {
        Modifier.tactileOffsetShadow(
            offsetY = HelStopDimens.TactileChipLip,
            cornerRadius = HelStopDimens.RadiusPill,
            color = colors.borderStrong,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = HelStopDimens.MinTouchTarget, minHeight = HelStopDimens.MinTouchTarget)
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
                .padding(bottom = if (selected) HelStopDimens.TactileChipLip else 0.dp)
                .then(shadowModifier),
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(HelStopDimens.BorderStrong, colors.borderStrong),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (!selected && modeColors != null) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(modeColors.fill)
                            .border(width = HelStopDimens.Hairline, color = colors.borderStrong, shape = CircleShape),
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
