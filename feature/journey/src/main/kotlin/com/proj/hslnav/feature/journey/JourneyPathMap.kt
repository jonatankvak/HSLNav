package com.proj.hslnav.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavColors
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.GeoPoint
import kotlin.math.cos

/**
 * Draws a journey's shape and stops without a basemap, so playback and the reveal animation never
 * wait for map tiles.
 */
@Composable
internal fun JourneyPathMap(
    path: List<GeoPoint>,
    stops: List<JourneyMapStop>,
    modifier: Modifier = Modifier,
    showPosition: Boolean = false,
    pathFraction: () -> Float = { 1f },
    stopScale: (index: Int) -> Float = { 1f },
) {
    val colors = HslNavTheme.colors
    val shape = RoundedCornerShape(HslNavDimens.RadiusCard)

    Spacer(
        modifier = modifier
            .height(180.dp)
            .background(colors.surface, shape)
            .border(HslNavDimens.BorderStrong, colors.borderStrong, shape)
            .padding(HslNavDimens.Space24)
            .semantics { contentDescription = "Journey path with ${stops.size} stops" }
            .drawWithCache {
                val projectionPoints = if (path.isNotEmpty()) path else stops.map(JourneyMapStop::position)
                if (projectionPoints.isEmpty() || size.width <= 0f || size.height <= 0f) {
                    return@drawWithCache onDrawBehind {}
                }

                val toOffset = fitInside(projectionPoints, size)
                val projectedPoints = path.map(toOffset)
                val projectedStops = stops.map { toOffset(it.position) }
                val borderStroke = Stroke(8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val surfaceStroke = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val actionStroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val trailPath = Path()
                val positionHaloRadius = 9.dp.toPx()
                val positionDotRadius = 6.dp.toPx()
                val stopBaseRadius = 7.dp.toPx()
                val stopBorderExtra = 1.5.dp.toPx()
                val stopInnerInset = 2.dp.toPx()

                onDrawBehind {
                    val tip = drawTrail(
                        points = projectedPoints,
                        fraction = pathFraction().coerceIn(0f, 1f),
                        trailPath = trailPath,
                        borderStroke = borderStroke,
                        surfaceStroke = surfaceStroke,
                        actionStroke = actionStroke,
                        colors = colors,
                    )
                    stops.forEachIndexed { index, stop ->
                        drawStop(
                            stop = stop,
                            center = projectedStops[index],
                            scale = stopScale(index),
                            baseRadius = stopBaseRadius,
                            borderExtra = stopBorderExtra,
                            innerInset = stopInnerInset,
                            colors = colors,
                        )
                    }
                    if (showPosition && tip != null) {
                        drawCircle(colors.surface, radius = positionHaloRadius, center = tip)
                        drawCircle(colors.live, radius = positionDotRadius, center = tip)
                    }
                }
            },
    )
}

/** Returns the projection that centers [points] inside [size], keeping its proportions. */
private fun fitInside(points: List<GeoPoint>, size: Size): (GeoPoint) -> Offset {
    val minLatitude = points.minOf(GeoPoint::latitude)
    val maxLatitude = points.maxOf(GeoPoint::latitude)
    val minLongitude = points.minOf(GeoPoint::longitude)
    val maxLongitude = points.maxOf(GeoPoint::longitude)
    // A degree of longitude is shorter than a degree of latitude this far north.
    val longitudeScale = cos(Math.toRadians(minLatitude))
    val width = ((maxLongitude - minLongitude) * longitudeScale).coerceAtLeast(MinSpanDegrees)
    val height = (maxLatitude - minLatitude).coerceAtLeast(MinSpanDegrees)
    val scale = minOf(size.width / width, size.height / height)
    val centerLatitude = (minLatitude + maxLatitude) / 2
    val centerLongitude = (minLongitude + maxLongitude) / 2
    return { point ->
        Offset(
            x = (size.width / 2 + (point.longitude - centerLongitude) * longitudeScale * scale).toFloat(),
            y = (size.height / 2 - (point.latitude - centerLatitude) * scale).toFloat(),
        )
    }
}

/** Draws the first [fraction] of the trail using the cached [trailPath] and returns its end. */
private fun DrawScope.drawTrail(
    points: List<Offset>,
    fraction: Float,
    trailPath: Path,
    borderStroke: Stroke,
    surfaceStroke: Stroke,
    actionStroke: Stroke,
    colors: HslNavColors,
): Offset? = when (points.size) {
    0 -> null
    1 -> {
        val first = points.first()
        drawCircle(colors.borderStrong, radius = borderStroke.width / 2f, center = first)
        drawCircle(colors.surface, radius = surfaceStroke.width / 2f, center = first)
        drawCircle(colors.action, radius = actionStroke.width / 2f, center = first)
        first
    }
    else -> {
        val first = points.first()
        val end = points.lastIndex * fraction
        val lastWholePoint = end.toInt().coerceIn(0, points.lastIndex)
        val tip = if (lastWholePoint >= points.lastIndex) {
            points.last()
        } else {
            lerp(points[lastWholePoint], points[lastWholePoint + 1], end - lastWholePoint)
        }

        trailPath.rewind()
        trailPath.moveTo(first.x, first.y)
        for (index in 1..lastWholePoint) {
            val point = points[index]
            trailPath.lineTo(point.x, point.y)
        }
        trailPath.lineTo(tip.x, tip.y)

        drawPath(trailPath, colors.borderStrong, style = borderStroke)
        drawPath(trailPath, colors.surface, style = surfaceStroke)
        drawPath(trailPath, colors.action, style = actionStroke)
        tip
    }
}

private fun DrawScope.drawStop(
    stop: JourneyMapStop,
    center: Offset,
    scale: Float,
    baseRadius: Float,
    borderExtra: Float,
    innerInset: Float,
    colors: HslNavColors,
) {
    if (scale <= 0f) return
    val radius = baseRadius * scale
    if (stop.isNewDiscovery) {
        drawCircle(colors.reward, radius * 2, center, alpha = 0.4f)
    }
    drawCircle(if (stop.isKept) colors.borderStrong else colors.undiscoveredPin, radius + borderExtra, center)
    drawCircle(colors.surface, radius, center)
    if (stop.isKept) {
        drawCircle(
            color = colors.modeColors(stop.mode.toModeTone()).fill,
            radius = (radius - innerInset * scale).coerceAtLeast(0f),
            center = center,
        )
    }
}

/** About 500 m, so a stop beside a very short path still lands inside the map. */
private const val MinSpanDegrees = 0.005
