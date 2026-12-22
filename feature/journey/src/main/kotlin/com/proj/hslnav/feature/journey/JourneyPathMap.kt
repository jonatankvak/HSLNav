package com.proj.hslnav.feature.journey

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    Canvas(
        modifier = modifier
            .height(180.dp)
            .background(colors.surface, shape)
            .border(HslNavDimens.BorderStrong, colors.borderStrong, shape)
            .padding(HslNavDimens.Space24)
            .semantics { contentDescription = "Journey path with ${stops.size} stops" },
    ) {
        val toOffset = fitInside(path, size)
        val points = path.map(toOffset)
        val tip = drawTrail(points, pathFraction(), colors)
        stops.forEachIndexed { index, stop ->
            drawStop(stop, toOffset(stop.position), stopScale(index), colors)
        }
        if (showPosition) {
            drawCircle(colors.surface, radius = 9.dp.toPx(), center = tip)
            drawCircle(colors.live, radius = 6.dp.toPx(), center = tip)
        }
    }
}

/** Returns the projection that centers [path] inside [size], keeping its proportions. */
private fun fitInside(path: List<GeoPoint>, size: Size): (GeoPoint) -> Offset {
    val minLatitude = path.minOf(GeoPoint::latitude)
    val maxLatitude = path.maxOf(GeoPoint::latitude)
    val minLongitude = path.minOf(GeoPoint::longitude)
    val maxLongitude = path.maxOf(GeoPoint::longitude)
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

/** Draws the first [fraction] of the trail and returns where it ends. */
private fun DrawScope.drawTrail(points: List<Offset>, fraction: Float, colors: HslNavColors): Offset {
    val end = points.lastIndex * fraction
    val lastWholePoint = end.toInt()
    val tip = if (lastWholePoint == points.lastIndex) {
        points.last()
    } else {
        lerp(points[lastWholePoint], points[lastWholePoint + 1], end - lastWholePoint)
    }
    val trail = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.take(lastWholePoint + 1).forEach { lineTo(it.x, it.y) }
        lineTo(tip.x, tip.y)
    }
    listOf(8.dp to colors.borderStrong, 6.dp to colors.surface, 4.dp to colors.action).forEach { (width, color) ->
        drawPath(trail, color, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    return tip
}

private fun DrawScope.drawStop(stop: JourneyMapStop, center: Offset, scale: Float, colors: HslNavColors) {
    if (scale <= 0f) return
    val radius = 7.dp.toPx() * scale
    if (stop.isNewDiscovery) {
        drawCircle(colors.reward, radius * 2, center, alpha = 0.4f)
    }
    drawCircle(if (stop.isKept) colors.borderStrong else colors.undiscoveredPin, radius + 1.5.dp.toPx(), center)
    drawCircle(colors.surface, radius, center)
    if (stop.isKept) {
        drawCircle(colors.modeColors(stop.mode.toModeTone()).fill, radius - 2.dp.toPx() * scale, center)
    }
}

/** About 500 m, so a stop beside a very short path still lands inside the map. */
private const val MinSpanDegrees = 0.005
