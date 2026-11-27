package com.proj.hslnav.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Crisp `1.75.dp`-stroke tintable vector icons matching Figma `00 / Nordic Slate Tokens & Components`.
 * Each icon is defined once and recolored via Compose `tint` across inactive, active, and disabled states.
 */
object HslNavIcons {

    /** Compass glyph for the Explore bottom navigation tab. */
    val Explore: ImageVector by lazy {
        ImageVector.Builder(
            name = "HslNavExplore",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Outer compass circle (center 12,12 radius 9)
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3f, 12f)
                arcTo(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = true, 21f, 12f)
                close()
                // Compass diamond needle
                moveTo(15.8f, 8.2f)
                lineTo(13.8f, 13.8f)
                lineTo(8.2f, 15.8f)
                lineTo(10.2f, 10.2f)
                close()
            }
        }.build()
    }

    /** Front-view transit train/tram glyph for the Journeys bottom navigation tab. */
    val Journeys: ImageVector by lazy {
        ImageVector.Builder(
            name = "HslNavJourneys",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Train body (rounded rect x=5..19, y=3..17.5, r=3)
                moveTo(8f, 3.5f)
                lineTo(16f, 3.5f)
                quadTo(19f, 3.5f, 19f, 6.5f)
                lineTo(19f, 14.5f)
                quadTo(19f, 17.5f, 16f, 17.5f)
                lineTo(8f, 17.5f)
                quadTo(5f, 17.5f, 5f, 14.5f)
                lineTo(5f, 6.5f)
                quadTo(5f, 3.5f, 8f, 3.5f)
                close()
                // Windshield divider
                moveTo(5f, 10.5f)
                lineTo(19f, 10.5f)
                // Headlights
                moveTo(8.5f, 14f)
                lineTo(9.2f, 14f)
                moveTo(14.8f, 14f)
                lineTo(15.5f, 14f)
                // Rail feet
                moveTo(8.5f, 17.5f)
                lineTo(6.5f, 20.5f)
                moveTo(15.5f, 17.5f)
                lineTo(17.5f, 20.5f)
            }
        }.build()
    }

    /** Minimal person glyph for the Profile bottom navigation tab. */
    val Profile: ImageVector by lazy {
        ImageVector.Builder(
            name = "HslNavProfile",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Head circle (center 12,8 radius 3.5)
                moveTo(15.5f, 8f)
                arcTo(3.5f, 3.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8.5f, 8f)
                arcTo(3.5f, 3.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 15.5f, 8f)
                close()
                // Shoulders arc
                moveTo(5f, 19.5f)
                curveTo(5f, 16f, 8.1f, 14f, 12f, 14f)
                curveTo(15.9f, 14f, 19f, 16f, 19f, 19.5f)
            }
        }.build()
    }

    /** Crisp checkmark glyph for [HslNavCheckbox]. */
    val Check: ImageVector by lazy {
        ImageVector.Builder(
            name = "HslNavCheck",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(
                fill = null,
                pathFillType = PathFillType.NonZero,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 8.2f)
                lineTo(6.6f, 11.3f)
                lineTo(12.5f, 4.8f)
            }
        }.build()
    }

    /** Forward arrow glyph for primary actions such as Start journey. */
    val ArrowForward: ImageVector by lazy {
        ImageVector.Builder(
            name = "HslNavArrowForward",
            defaultWidth = 18.dp,
            defaultHeight = 18.dp,
            viewportWidth = 18f,
            viewportHeight = 18f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.75f, 9f)
                lineTo(14.25f, 9f)
                moveTo(9.75f, 4.5f)
                lineTo(14.25f, 9f)
                lineTo(9.75f, 13.5f)
            }
        }.build()
    }
}
