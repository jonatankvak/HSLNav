package com.helstop.core.maps

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helstop.core.designsystem.HelStopColors
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.PlusJakartaSansFontFamily
import com.helstop.core.model.dominantTransitMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.map.MapState
import org.maplibre.compose.overlay.MapOverlayScope
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.util.DpPadding
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Point

/**
 * Already-known **Stops** on the revealed **Journey**: small pins without labels (`DESIGN.md` §7.3).
 */
@Composable
internal fun RewardKnownStopLayers(
    knownStops: FeatureCollection<Point, JsonObject>,
    colors: HelStopColors,
) {
    val source = rememberGeoJsonSource(data = GeoJsonData.Features(knownStops))
    val modeColor = remember(colors) { colors.primaryModeColorExpression(unknown = colors.action) }

    CircleLayer(
        id = RewardKnownStopsRingLayer,
        source = source,
        radius = const(KnownStopRingRadius),
        color = const(colors.surface),
        strokeColor = const(colors.borderStrong),
        strokeWidth = const(KnownStopStrokeWidth),
    )
    CircleLayer(
        id = RewardKnownStopsCoreLayer,
        source = source,
        radius = const(KnownStopCoreRadius),
        color = modeColor,
    )
}

/**
 * Newly discovered **Stops** on the revealed **Journey**: larger gold-glowing pins with expanding
 * halo ripples and crisp stop name pills (`DESIGN.md` §6.1 Beat 2 & §7.3). All labels render above
 * all pins so a pin never covers another stop's name.
 */
@Composable
internal fun MapOverlayScope.RewardNewStopOverlays(
    overlay: RewardMapOverlay,
    colors: HelStopColors,
) {
    val newStops = overlay.newStops
    if (newStops.isEmpty()) return

    val scales = remember(overlay.journeyId, newStops) {
        List(newStops.size) { Animatable(if (overlay.isAnimationFinished) 1f else 0f) }
    }
    val ripples = remember(overlay.journeyId, newStops) {
        List(newStops.size) { Animatable(if (overlay.isAnimationFinished) 1f else 0f) }
    }

    LaunchedEffect(overlay.journeyId, newStops, overlay.revealNewStops, overlay.isAnimationFinished) {
        if (overlay.isAnimationFinished) {
            scales.forEach { it.snapTo(1f) }
            ripples.forEach { it.snapTo(1f) }
            return@LaunchedEffect
        }
        if (!overlay.revealNewStops) return@LaunchedEffect
        val staggerMs = stopStaggerMillis(newStops.size)
        newStops.indices.forEach { index ->
            launch {
                delay(index * staggerMs)
                launch {
                    scales[index].animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 420f))
                }
                launch {
                    ripples[index].animateTo(
                        1f,
                        tween(durationMillis = RippleDurationMs, easing = LinearOutSlowInEasing),
                    )
                }
            }
        }
    }

    // Pass 1: pins centered on each geographic coordinate.
    newStops.forEachIndexed { index, stop ->
        val modeColor = colors.modeColors(stop.modes.dominantTransitMode()).fill
        key("pin-${stop.id}") {
            RewardNewStopPin(
                modeColor = modeColor,
                colors = colors,
                scaleProvider = { scales[index].value },
                rippleProvider = { ripples[index].value },
                showRipple = !overlay.isAnimationFinished,
                modifier = Modifier.placedAt(stop.position.toPosition(), alignment = Alignment.Center),
            )
        }
    }

    // Pass 2: stop name pills placed beside each pin so labels always sit above pins.
    if (overlay.revealNewStops || overlay.isAnimationFinished) {
        newStops.forEachIndexed { index, stop ->
            key("label-${stop.id}") {
                RewardStopLabel(
                    name = stop.name,
                    colors = colors,
                    scaleProvider = { scales[index].value },
                    modifier = Modifier
                        .placedAt(stop.position.toPosition(), alignment = Alignment.CenterStart)
                        .padding(start = StopLabelStartOffset),
                )
            }
        }
    }
}

/** Fits the revealed **Journey** between the top HUD and the bottom Reward Panel until the player pans the map. */
@Composable
internal fun FitRewardBounds(
    mapState: MapState,
    overlay: RewardMapOverlay,
    coveredEdges: PaddingValues,
) {
    val safeHorizontal = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val direction = LocalLayoutDirection.current
    val bounds = remember(overlay.journeyId, overlay.trail, overlay.knownStops, overlay.newStops) {
        val points = buildList {
            overlay.trail?.points?.let(::addAll)
            overlay.knownStops.forEach { add(it.position) }
            overlay.newStops.forEach { add(it.position) }
        }
        points.toBounds(RewardMinSpanDegrees)
    }
    var hasFittedInitial by remember(overlay.journeyId) { mutableStateOf(false) }
    var isMovedByPlayer by rememberSaveable(overlay.journeyId) { mutableStateOf(false) }
    LaunchedEffect(mapState, overlay.journeyId, hasFittedInitial) {
        if (!hasFittedInitial || isMovedByPlayer) return@LaunchedEffect
        awaitPlayerGestureAfterFit(snapshotFlow { mapState.cameraMoveReason })
        isMovedByPlayer = true
    }
    val mapSize by remember(mapState) { derivedStateOf { mapState.viewport?.size } }
    val bottomInset = coveredEdges.calculateBottomPadding()
    val fitPadding = rewardFitPadding(
        mapSize = mapSize,
        coveredEdges = coveredEdges,
        safeHorizontal = safeHorizontal,
        direction = direction,
        hasNewStopLabels = overlay.newStops.isNotEmpty(),
    )

    LaunchedEffect(mapState, bounds, fitPadding, mapSize, bottomInset) {
        if (bounds != null && mapSize != null && !isMovedByPlayer) {
            mapState.fitCameraToBounds(bounds.toBoundingBox(), CameraFit(fitPadding = fitPadding))
            hasFittedInitial = true
        }
    }
}

/**
 * Waits for a real player gesture after the initial reward fit. Drops the initial emission so a
 * stale [CameraMoveReason.Gesture] left over from panning Explore earlier never aborts fitting.
 */
internal suspend fun awaitPlayerGestureAfterFit(cameraMoveReasons: Flow<CameraMoveReason>) {
    cameraMoveReasons.drop(1).first { it == CameraMoveReason.Gesture }
}

/**
 * Margin inside [MaplibreMap]'s viewport insets (which already include the bottom panel) so the
 * revealed path and its stop name labels sit comfortably between the top HUD and the Reward Panel.
 */
internal fun rewardFitPadding(
    mapSize: DpSize?,
    coveredEdges: PaddingValues,
    safeHorizontal: PaddingValues,
    direction: LayoutDirection,
    hasNewStopLabels: Boolean,
): DpPadding {
    val width = mapSize?.width ?: 390.dp
    val height = mapSize?.height ?: 800.dp
    val bottomInset = coveredEdges.calculateBottomPadding()
    val availableHeight = (height - bottomInset).coerceAtLeast(0.dp)

    val desiredTop = coveredEdges.calculateTopPadding() + RewardFitMargin
    val desiredBottom = RewardFitBottomMargin
    val top = desiredTop.coerceAtMost((availableHeight - MinVisibleSpan - desiredBottom).coerceAtLeast(0.dp))
    val bottom = desiredBottom.coerceAtMost((availableHeight - top - MinVisibleSpan).coerceAtLeast(0.dp))

    val safeLeft = safeHorizontal.calculateLeftPadding(direction)
    val safeRight = safeHorizontal.calculateRightPadding(direction)
    val extraForLabels = if (hasNewStopLabels) minOf(StopLabelRightMargin, width * 0.24f) else 0.dp
    val left = (safeLeft + RewardFitMargin).coerceAtMost((width - MinVisibleSpan) / 2f)
    val right = (safeRight + RewardFitMargin + extraForLabels)
        .coerceAtMost((width - left - MinVisibleSpan).coerceAtLeast(0.dp))

    return DpPadding(left = left, top = top, right = right, bottom = bottom)
}

internal fun stopStaggerMillis(stopCount: Int): Long = when {
    stopCount <= 1 -> 0L
    stopCount <= 6 -> DefaultStopStaggerMs
    else -> (MaxTotalStopStaggerMs / (stopCount - 1)).coerceAtLeast(25L)
}

@Composable
private fun RewardNewStopPin(
    modeColor: Color,
    colors: HelStopColors,
    scaleProvider: () -> Float,
    rippleProvider: () -> Float,
    showRipple: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .size(NewStopCanvasSize)
            .clearAndSetSemantics {},
    ) {
        val scale = scaleProvider().coerceAtLeast(0f)
        if (scale <= 0f) return@Canvas
        val ripple = rippleProvider().coerceIn(0f, 1f)
        if (showRipple && ripple > 0f && ripple < 1f) {
            val startRadius = 18.dp.toPx()
            val endRadius = 32.dp.toPx()
            val rippleRadius = startRadius + (endRadius - startRadius) * ripple
            drawCircle(
                color = colors.reward.copy(alpha = (1f - ripple) * 0.6f),
                radius = rippleRadius,
                style = Stroke(width = 3.dp.toPx()),
            )
        }
        // Outer Gold Glow (46dp) & Inner Gold Glow Core (36dp) matching Penpot.
        drawCircle(color = colors.reward.copy(alpha = 0.30f), radius = 23.dp.toPx() * scale)
        drawCircle(color = colors.reward.copy(alpha = 0.70f), radius = 18.dp.toPx() * scale)
        // White Ring (27dp) with 2dp inner asphalt ink outline.
        val ringRadius = 13.5.dp.toPx() * scale
        val strokeWidth = 2.dp.toPx() * scale
        drawCircle(color = colors.surface, radius = ringRadius)
        drawCircle(
            color = colors.borderStrong,
            radius = (ringRadius - strokeWidth / 2f).coerceAtLeast(0f),
            style = Stroke(width = strokeWidth),
        )
        // Mode-colored Core (17dp).
        drawCircle(color = modeColor, radius = 8.5.dp.toPx() * scale)
    }
}

@Composable
private fun RewardStopLabel(
    name: String,
    colors: HelStopColors,
    scaleProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .graphicsLayer {
                val scale = scaleProvider().coerceAtLeast(0f)
                scaleX = scale
                scaleY = scale
                alpha = scale.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .heightIn(min = StopLabelMinHeight)
            .widthIn(max = StopLabelMaxWidth)
            .clip(CircleShape)
            .background(colors.surface)
            .border(HelStopDimens.BorderStrong, colors.borderStrong, CircleShape)
            .padding(horizontal = StopLabelHorizontalPadding, vertical = StopLabelVerticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = name,
            style = StopLabelTextStyle.copy(color = colors.inkPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun rememberTransitMapInteractions(
    mapState: MapState,
    isShowingRewards: Boolean,
    onClick: ((itemId: String?) -> Unit)?,
): MapInteractions {
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)
    val rewardsActive by rememberUpdatedState(isShowingRewards)
    var clickQueryJob by remember { mutableStateOf<Job?>(null) }
    return remember(mapState, scope) {
        MapInteractions {
            callbacks {
                click {
                    onEvent { event ->
                        val handler = currentOnClick ?: return@onEvent ClickResult.Pass
                        if (rewardsActive) {
                            handler(null)
                            return@onEvent ClickResult.Pass
                        }
                        val hitRect = DpRect(
                            left = event.screenOffset.x - RewardTapHitRadius,
                            top = event.screenOffset.y - RewardTapHitRadius,
                            right = event.screenOffset.x + RewardTapHitRadius,
                            bottom = event.screenOffset.y + RewardTapHitRadius,
                        )
                        clickQueryJob?.cancel()
                        clickQueryJob = scope.launch {
                            val features = mapState.queryRenderedFeatures(
                                rect = hitRect,
                                layerIds = ClickableStopLayerIds,
                            )
                            handler(pickNearestFeatureId(features, event.position))
                        }
                        ClickResult.Pass
                    }
                }
            }
        }
    }
}

private val RewardTapHitRadius = 24.dp

private const val RewardKnownStopsRingLayer = "helstop-reward-known-stops-ring"
private const val RewardKnownStopsCoreLayer = "helstop-reward-known-stops-core"

private const val RewardMinSpanDegrees = 0.008
private const val DefaultStopStaggerMs = 80L
private const val MaxTotalStopStaggerMs = 450L
private const val RippleDurationMs = 500

private val KnownStopRingRadius = 8.dp
private val KnownStopCoreRadius = 3.5.dp
private val KnownStopStrokeWidth = 2.dp

/** Extra canvas room around the 46dp gold glow so the expanding ripple ring never clips. */
private val NewStopCanvasSize = 68.dp
private val StopLabelStartOffset = 26.dp
private val StopLabelMinHeight = 26.dp
private val StopLabelMaxWidth = 160.dp
private val StopLabelHorizontalPadding = 10.dp
private val StopLabelVerticalPadding = 4.dp
private val RewardFitMargin = HelStopDimens.Space24

/** Clears MapLibre's bottom-left attribution pill plus a new stop's 46dp gold glow above the Reward Panel. */
private val RewardFitBottomMargin = 64.dp
private val StopLabelRightMargin = 96.dp
private val MinVisibleSpan: Dp = 80.dp

private val StopLabelTextStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 12.sp,
    lineHeight = 16.sp,
)
