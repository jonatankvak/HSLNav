package com.proj.hslnav.core.maps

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
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavColors
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.dominantTransitMode

/**
 * One **Journey** without a basemap, so the reveal animation never waits for map tiles.
 *
 * @param pathFraction how much of the trail is drawn, from 0 to 1.
 * @param locationScale size of the marker of the location at this index of [JourneyMapData.locations].
 */
@Composable
fun JourneyPathMap(
    journey: JourneyMapData,
    pathFraction: () -> Float,
    locationScale: (index: Int) -> Float,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val shape = RoundedCornerShape(HslNavDimens.RadiusCard)

    Spacer(
        modifier = modifier
            .height(180.dp)
            .background(colors.surface, shape)
            .border(HslNavDimens.BorderStrong, colors.borderStrong, shape)
            .padding(HslNavDimens.Space24)
            .semantics { contentDescription = "Journey path with ${journey.locationCountText}" }
            .drawWithCache {
                val bounds = journey.bounds(MinSpanDegrees)
                if (bounds == null || size.width <= 0f || size.height <= 0f) {
                    return@drawWithCache onDrawBehind {}
                }

                val toOffset = bounds.projectionInto(size)
                val trailPoints = journey.trail.points.map(toOffset)
                val trailLines = trailLines(colors)
                val trailPath = Path()
                val markers = journey.locations.map { location ->
                    Marker(
                        center = toOffset(location.position),
                        style = DiscoveredMarkerStyle.of(location.kind),
                        color = colors.modeColors(location.modes.dominantTransitMode()).fill,
                        isNew = location.newlyDiscovered,
                    )
                }

                onDrawBehind {
                    drawTrail(trailPoints, pathFraction(), trailPath, trailLines)
                    // All halos are below all markers, as on the basemap.
                    markers.forEachIndexed { index, marker ->
                        if (marker.isNew) drawHalo(marker, locationScale(index), colors)
                    }
                    markers.forEachIndexed { index, marker -> drawMarker(marker, locationScale(index), colors) }
                }
            },
    )
}

private class TrailLine(val color: Color, val stroke: Stroke)

private class Marker(
    val center: Offset,
    val style: DiscoveredMarkerStyle,
    val color: Color,
    val isNew: Boolean,
)

private fun Density.trailLines(colors: HslNavColors): List<TrailLine> = listOf(
    colors.borderStrong to TrailStyle.InkCasingWidth,
    colors.surface to TrailStyle.CasingWidth,
    colors.action to TrailStyle.CoreWidth,
).map { (color, width) ->
    TrailLine(color, Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Where the drawn part of a trail ends: at [position], after the point at [lastPointIndex]. */
internal data class TrailTip(val lastPointIndex: Int, val position: Offset)

/** The tip after [fraction] of these points, which must not be empty. */
internal fun List<Offset>.trailTipAt(fraction: Float): TrailTip {
    val end = lastIndex * fraction.coerceIn(0f, 1f)
    val lastPointIndex = end.toInt()
    val position = if (lastPointIndex == lastIndex) {
        last()
    } else {
        lerp(this[lastPointIndex], this[lastPointIndex + 1], end - lastPointIndex)
    }
    return TrailTip(lastPointIndex, position)
}

/** Draws the first [fraction] of the trail, reusing [path]. */
private fun DrawScope.drawTrail(points: List<Offset>, fraction: Float, path: Path, lines: List<TrailLine>) {
    if (points.isEmpty()) return
    val first = points.first()
    if (points.size == 1) {
        lines.forEach { drawCircle(it.color, radius = it.stroke.width / 2, center = first) }
        return
    }
    val tip = points.trailTipAt(fraction)
    path.rewind()
    path.moveTo(first.x, first.y)
    for (index in 1..tip.lastPointIndex) {
        path.lineTo(points[index].x, points[index].y)
    }
    path.lineTo(tip.position.x, tip.position.y)
    lines.forEach { drawPath(path, it.color, style = it.stroke) }
}

private fun DrawScope.drawHalo(marker: Marker, scale: Float, colors: HslNavColors) = drawDot(
    color = colors.reward,
    radius = marker.style.haloRadius,
    marker = marker,
    scale = scale,
    alpha = DiscoveredMarkerStyle.HALO_OPACITY,
)

private fun DrawScope.drawMarker(marker: Marker, scale: Float, colors: HslNavColors) {
    val style = marker.style
    drawDot(colors.borderStrong, style.ringRadius + DiscoveredMarkerStyle.RingOutlineWidth, marker, scale)
    drawDot(colors.surface, style.ringRadius, marker, scale)
    if (style.coreOutlineWidth > 0.dp) {
        drawDot(colors.borderStrong, style.coreRadius + style.coreOutlineWidth, marker, scale)
    }
    drawDot(marker.color, style.coreRadius, marker, scale)
    if (style.pipRadius > 0.dp) drawDot(colors.surface, style.pipRadius, marker, scale)
}

private fun DrawScope.drawDot(color: Color, radius: Dp, marker: Marker, scale: Float, alpha: Float = 1f) {
    if (scale > 0f) drawCircle(color, radius.toPx() * scale, marker.center, alpha)
}

/** About 500 m. Closer than [JourneyMap] goes, because there are no streets to recognize here. */
private const val MinSpanDegrees = 0.005
