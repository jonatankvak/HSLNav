package com.helstop.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

val HelStopLineDrawingSize = 48.dp

private const val DRAWING_VIEWPORT = 48f
private const val DRAWING_STROKE_WIDTH = 2f

/**
 * A drawing in the style of the Penpot component *Territory Drawing*: round lines, `2` wide on a
 * `48 x 48` canvas. Tint it where it is shown.
 *
 * @param pathData SVG path data.
 */
fun helStopLineDrawing(name: String, pathData: String): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = HelStopLineDrawingSize,
    defaultHeight = HelStopLineDrawingSize,
    viewportWidth = DRAWING_VIEWPORT,
    viewportHeight = DRAWING_VIEWPORT,
).addPath(
    pathData = addPathNodes(pathData),
    stroke = SolidColor(Color.Black),
    strokeLineWidth = DRAWING_STROKE_WIDTH,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
).build()
