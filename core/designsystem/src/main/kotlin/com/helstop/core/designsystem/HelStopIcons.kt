/*
 * Vector path data derived from Phosphor Icons (Light weight) — https://phosphoricons.com/
 *
 * MIT License
 *
 * Copyright (c) 2020 Phosphor Icons
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package com.helstop.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * App icon set using Phosphor Icons (Light weight, MIT License — https://phosphoricons.com/).
 *
 * The icons used by HelStop are defined inline as [ImageVector]s rather than pulling the full
 * ~9,000-class Phosphor icon artifact into R8, Lint, and DEXing. Features use these aliases so
 * the icon family stays isolated in `:core:designsystem`. [Path], [Alert], [Achieved], and [Locked] are HelStop's own.
 */
object HelStopIcons {
    val Explore: ImageVector by lazy {
        phosphorLightIcon("Compass") {
            moveTo(128.0f, 26.0f)
            arcTo(102.0f, 102.0f, 0.0f, true, false, 230.0f, 128.0f)
            arcTo(102.12f, 102.12f, 0.0f, false, false, 128.0f, 26.0f)
            close()
            moveTo(128.0f, 218.0f)
            arcToRelative(90.0f, 90.0f, 0.0f, true, true, 90.0f, -90.0f)
            arcTo(90.1f, 90.1f, 0.0f, false, true, 128.0f, 218.0f)
            close()
            moveTo(173.32f, 74.63f)
            lineToRelative(-64.0f, 32.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, -2.69f, 2.69f)
            lineToRelative(-32.0f, 64.0f)
            arcTo(6.0f, 6.0f, 0.0f, false, false, 80.0f, 182.0f)
            arcToRelative(6.06f, 6.06f, 0.0f, false, false, 2.68f, -0.63f)
            lineToRelative(64.0f, -32.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 2.69f, -2.69f)
            lineToRelative(32.0f, -64.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, -8.05f, -8.05f)
            close()
            moveTo(139.53f, 139.53f)
            lineTo(93.42f, 162.58f)
            lineToRelative(23.0f, -46.11f)
            lineToRelative(46.11f, -23.0f)
            close()
        }
    }

    val Journeys: ImageVector by lazy {
        phosphorLightIcon("Train") {
            moveTo(184.0f, 26.0f)
            lineTo(72.0f, 26.0f)
            arcTo(30.0f, 30.0f, 0.0f, false, false, 42.0f, 56.0f)
            lineTo(42.0f, 184.0f)
            arcToRelative(30.0f, 30.0f, 0.0f, false, false, 30.0f, 30.0f)
            lineTo(84.0f, 214.0f)
            lineTo(67.2f, 236.4f)
            arcToRelative(6.0f, 6.0f, 0.0f, true, false, 9.6f, 7.2f)
            lineTo(99.0f, 214.0f)
            horizontalLineToRelative(58.0f)
            lineToRelative(22.2f, 29.6f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 9.6f, -7.2f)
            lineTo(172.0f, 214.0f)
            horizontalLineToRelative(12.0f)
            arcToRelative(30.0f, 30.0f, 0.0f, false, false, 30.0f, -30.0f)
            lineTo(214.0f, 56.0f)
            arcTo(30.0f, 30.0f, 0.0f, false, false, 184.0f, 26.0f)
            close()
            moveTo(54.0f, 122.0f)
            lineTo(54.0f, 78.0f)
            horizontalLineToRelative(68.0f)
            verticalLineToRelative(44.0f)
            close()
            moveTo(134.0f, 78.0f)
            horizontalLineToRelative(68.0f)
            verticalLineToRelative(44.0f)
            lineTo(134.0f, 122.0f)
            close()
            moveTo(72.0f, 38.0f)
            lineTo(184.0f, 38.0f)
            arcToRelative(18.0f, 18.0f, 0.0f, false, true, 18.0f, 18.0f)
            lineTo(202.0f, 66.0f)
            lineTo(54.0f, 66.0f)
            lineTo(54.0f, 56.0f)
            arcTo(18.0f, 18.0f, 0.0f, false, true, 72.0f, 38.0f)
            close()
            moveTo(184.0f, 202.0f)
            lineTo(72.0f, 202.0f)
            arcToRelative(18.0f, 18.0f, 0.0f, false, true, -18.0f, -18.0f)
            lineTo(54.0f, 134.0f)
            lineTo(202.0f, 134.0f)
            verticalLineToRelative(50.0f)
            arcTo(18.0f, 18.0f, 0.0f, false, true, 184.0f, 202.0f)
            close()
            moveTo(182.0f, 172.0f)
            arcToRelative(10.0f, 10.0f, 0.0f, true, true, -10.0f, -10.0f)
            arcTo(10.0f, 10.0f, 0.0f, false, true, 182.0f, 172.0f)
            close()
            moveTo(94.0f, 172.0f)
            arcToRelative(10.0f, 10.0f, 0.0f, true, true, -10.0f, -10.0f)
            arcTo(10.0f, 10.0f, 0.0f, false, true, 94.0f, 172.0f)
            close()
        }
    }

    val Profile: ImageVector by lazy {
        phosphorLightIcon("User") {
            moveTo(229.19f, 213.0f)
            curveToRelative(-15.81f, -27.32f, -40.63f, -46.49f, -69.47f, -54.62f)
            arcToRelative(70.0f, 70.0f, 0.0f, true, false, -63.44f, 0.0f)
            curveTo(67.44f, 166.5f, 42.62f, 185.67f, 26.81f, 213.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, true, false, 10.38f, 6.0f)
            curveTo(56.4f, 185.81f, 90.34f, 166.0f, 128.0f, 166.0f)
            reflectiveCurveToRelative(71.6f, 19.81f, 90.81f, 53.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, true, false, 10.38f, -6.0f)
            close()
            moveTo(70.0f, 96.0f)
            arcToRelative(58.0f, 58.0f, 0.0f, true, true, 58.0f, 58.0f)
            arcTo(58.07f, 58.07f, 0.0f, false, true, 70.0f, 96.0f)
            close()
        }
    }

    val Check: ImageVector by lazy {
        phosphorLightIcon("Check") {
            moveTo(228.24f, 76.24f)
            lineToRelative(-128.0f, 128.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -8.48f, 0.0f)
            lineToRelative(-56.0f, -56.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, -8.48f)
            lineTo(96.0f, 191.51f)
            lineTo(219.76f, 67.76f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, 8.48f)
            close()
        }
    }

    val ArrowForward: ImageVector by lazy {
        phosphorLightIcon("ArrowRight") {
            moveTo(220.24f, 132.24f)
            lineToRelative(-72.0f, 72.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -8.48f, -8.48f)
            lineTo(201.51f, 134.0f)
            horizontalLineTo(40.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 0.0f, -12.0f)
            horizontalLineTo(201.51f)
            lineTo(139.76f, 60.24f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, -8.48f)
            lineToRelative(72.0f, 72.0f)
            arcTo(6.0f, 6.0f, 0.0f, false, true, 220.24f, 132.24f)
            close()
        }
    }

    /** A row that opens another screen of the app. */
    val CaretRight: ImageVector by lazy {
        phosphorLightIcon("CaretRight") {
            moveTo(180.24f, 132.24f)
            lineToRelative(-80.0f, 80.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -8.48f, -8.48f)
            lineTo(167.51f, 128.0f)
            lineTo(91.76f, 52.24f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, -8.48f)
            lineToRelative(80.0f, 80.0f)
            arcTo(6.0f, 6.0f, 0.0f, false, true, 180.24f, 132.24f)
            close()
        }
    }

    val Back: ImageVector by lazy {
        phosphorLightIcon("CaretLeft") {
            moveTo(164.24f, 203.76f)
            arcToRelative(6.0f, 6.0f, 0.0f, true, true, -8.48f, 8.48f)
            lineToRelative(-80.0f, -80.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 0.0f, -8.48f)
            lineToRelative(80.0f, -80.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, 8.48f)
            lineTo(88.49f, 128.0f)
            close()
        }
    }

    /** A row that leaves the app, such as a link to a website. */
    val OpenExternally: ImageVector by lazy {
        phosphorLightIcon("ArrowUpRight") {
            moveTo(198.0f, 64.0f)
            verticalLineTo(168.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -12.0f, 0.0f)
            verticalLineTo(78.48f)
            lineTo(68.24f, 196.24f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -8.48f, -8.48f)
            lineTo(177.52f, 70.0f)
            horizontalLineTo(88.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 0.0f, -12.0f)
            horizontalLineTo(192.0f)
            arcTo(6.0f, 6.0f, 0.0f, false, true, 198.0f, 64.0f)
            close()
        }
    }

    /** Opens more above it. */
    val CaretUp: ImageVector by lazy {
        phosphorLightIcon("CaretUp") {
            moveTo(212.24f, 164.24f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -8.48f, 0.0f)
            lineTo(128.0f, 88.49f)
            lineTo(52.24f, 164.24f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -8.48f, -8.48f)
            lineToRelative(80.0f, -80.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, 0.0f)
            lineToRelative(80.0f, 80.0f)
            arcTo(6.0f, 6.0f, 0.0f, false, true, 212.24f, 164.24f)
            close()
        }
    }

    val CaretDown: ImageVector by lazy {
        phosphorLightIcon("CaretDown") {
            moveTo(212.24f, 100.24f)
            lineToRelative(-80.0f, 80.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -8.48f, 0.0f)
            lineToRelative(-80.0f, -80.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, -8.48f)
            lineTo(128.0f, 167.51f)
            lineToRelative(75.76f, -75.75f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, 8.48f)
            close()
        }
    }

    val Recenter: ImageVector by lazy {
        phosphorLightIcon("Crosshair") {
            moveTo(232.0f, 122.0f)
            lineTo(221.8f, 122.0f)
            arcTo(94.13f, 94.13f, 0.0f, false, false, 134.0f, 34.2f)
            lineTo(134.0f, 24.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, -12.0f, 0.0f)
            lineTo(122.0f, 34.2f)
            arcTo(94.13f, 94.13f, 0.0f, false, false, 34.2f, 122.0f)
            lineTo(24.0f, 122.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 0.0f, 12.0f)
            lineTo(34.2f, 134.0f)
            arcTo(94.13f, 94.13f, 0.0f, false, false, 122.0f, 221.8f)
            lineTo(122.0f, 232.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 12.0f, 0.0f)
            lineTo(134.0f, 221.8f)
            arcTo(94.13f, 94.13f, 0.0f, false, false, 221.8f, 134.0f)
            lineTo(232.0f, 134.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 0.0f, -12.0f)
            close()
            moveTo(134.0f, 209.76f)
            lineTo(134.0f, 200.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, -12.0f, 0.0f)
            verticalLineToRelative(9.76f)
            arcTo(82.09f, 82.09f, 0.0f, false, true, 46.24f, 134.0f)
            lineTo(56.0f, 134.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 0.0f, -12.0f)
            lineTo(46.24f, 122.0f)
            arcTo(82.09f, 82.09f, 0.0f, false, true, 122.0f, 46.24f)
            lineTo(122.0f, 56.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 12.0f, 0.0f)
            lineTo(134.0f, 46.24f)
            arcTo(82.09f, 82.09f, 0.0f, false, true, 209.76f, 122.0f)
            lineTo(200.0f, 122.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 0.0f, 12.0f)
            horizontalLineToRelative(9.76f)
            arcTo(82.09f, 82.09f, 0.0f, false, true, 134.0f, 209.76f)
            close()
            moveTo(128.0f, 90.0f)
            arcToRelative(38.0f, 38.0f, 0.0f, true, false, 38.0f, 38.0f)
            arcTo(38.0f, 38.0f, 0.0f, false, false, 128.0f, 90.0f)
            close()
            moveTo(128.0f, 154.0f)
            arcToRelative(26.0f, 26.0f, 0.0f, true, true, 26.0f, -26.0f)
            arcTo(26.0f, 26.0f, 0.0f, false, true, 128.0f, 154.0f)
            close()
        }
    }

    val Close: ImageVector by lazy {
        phosphorLightIcon("X") {
            moveTo(204.24f, 195.76f)
            arcToRelative(6.0f, 6.0f, 0.0f, true, true, -8.48f, 8.48f)
            lineTo(128.0f, 136.49f)
            lineTo(60.24f, 204.24f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, -8.48f, -8.48f)
            lineTo(119.51f, 128.0f)
            lineTo(51.76f, 60.24f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, -8.48f)
            lineTo(128.0f, 119.51f)
            lineToRelative(67.76f, -67.75f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, true, 8.48f, 8.48f)
            lineTo(136.49f, 128.0f)
            close()
        }
    }

    /** Something about where the player is. */
    val Location: ImageVector by lazy {
        phosphorLightIcon("MapPin") {
            moveTo(128.0f, 66.0f)
            arcToRelative(38.0f, 38.0f, 0.0f, true, false, 38.0f, 38.0f)
            arcTo(38.0f, 38.0f, 0.0f, false, false, 128.0f, 66.0f)
            close()
            moveTo(128.0f, 130.0f)
            arcToRelative(26.0f, 26.0f, 0.0f, true, true, 26.0f, -26.0f)
            arcTo(26.0f, 26.0f, 0.0f, false, true, 128.0f, 130.0f)
            close()
            moveTo(128.0f, 18.0f)
            arcToRelative(86.1f, 86.1f, 0.0f, false, false, -86.0f, 86.0f)
            curveToRelative(0.0f, 30.91f, 14.34f, 63.74f, 41.47f, 94.94f)
            arcToRelative(252.32f, 252.32f, 0.0f, false, false, 41.09f, 38.0f)
            arcToRelative(6.0f, 6.0f, 0.0f, false, false, 6.88f, 0.0f)
            arcToRelative(252.32f, 252.32f, 0.0f, false, false, 41.09f, -38.0f)
            curveToRelative(27.13f, -31.2f, 41.47f, -64.0f, 41.47f, -94.94f)
            arcTo(86.1f, 86.1f, 0.0f, false, false, 128.0f, 18.0f)
            close()
            moveTo(128.0f, 224.51f)
            curveTo(113.0f, 212.93f, 54.0f, 163.62f, 54.0f, 104.0f)
            arcToRelative(74.0f, 74.0f, 0.0f, false, true, 148.0f, 0.0f)
            curveTo(202.0f, 163.62f, 143.0f, 212.93f, 128.0f, 224.51f)
            close()
        }
    }

    /** Something about the player's phone. */
    val Phone: ImageVector by lazy {
        phosphorLightIcon("DeviceMobile") {
            moveTo(176.0f, 18.0f)
            lineTo(80.0f, 18.0f)
            arcTo(22.0f, 22.0f, 0.0f, false, false, 58.0f, 40.0f)
            lineTo(58.0f, 216.0f)
            arcToRelative(22.0f, 22.0f, 0.0f, false, false, 22.0f, 22.0f)
            horizontalLineToRelative(96.0f)
            arcToRelative(22.0f, 22.0f, 0.0f, false, false, 22.0f, -22.0f)
            lineTo(198.0f, 40.0f)
            arcTo(22.0f, 22.0f, 0.0f, false, false, 176.0f, 18.0f)
            close()
            moveTo(70.0f, 62.0f)
            lineTo(186.0f, 62.0f)
            lineTo(186.0f, 194.0f)
            lineTo(70.0f, 194.0f)
            close()
            moveTo(80.0f, 30.0f)
            horizontalLineToRelative(96.0f)
            arcToRelative(10.0f, 10.0f, 0.0f, false, true, 10.0f, 10.0f)
            lineTo(186.0f, 50.0f)
            lineTo(70.0f, 50.0f)
            lineTo(70.0f, 40.0f)
            arcTo(10.0f, 10.0f, 0.0f, false, true, 80.0f, 30.0f)
            close()
            moveTo(176.0f, 226.0f)
            lineTo(80.0f, 226.0f)
            arcToRelative(10.0f, 10.0f, 0.0f, false, true, -10.0f, -10.0f)
            lineTo(70.0f, 206.0f)
            lineTo(186.0f, 206.0f)
            verticalLineToRelative(10.0f)
            arcTo(10.0f, 10.0f, 0.0f, false, true, 176.0f, 226.0f)
            close()
        }
    }

    /** A way between two places, for a journey on an unknown vehicle. */
    val Path: ImageVector by lazy {
        strokeIcon("Path", strokeWidth = 25.0f) {
            moveTo(53.0f, 197.0f)
            curveTo(140.0f, 197.0f, 116.0f, 59.0f, 203.0f, 59.0f)
            dot(53.0f, 197.0f)
            dot(203.0f, 59.0f)
        }
    }

    /** Something went wrong. */
    val Alert: ImageVector by lazy {
        strokeIcon("Alert", strokeWidth = 16.0f) {
            moveTo(128.0f, 40.0f)
            lineTo(128.0f, 150.0f)
            dot(128.0f, 206.0f, radius = 3.0f)
        }
    }

    /** An **Achievement** that the player has. */
    val Achieved: ImageVector by lazy {
        strokeIcon("Achieved", strokeWidth = 34.0f) {
            moveTo(53.0f, 133.0f)
            lineTo(101.0f, 181.0f)
            lineTo(203.0f, 80.0f)
        }
    }

    /** An **Achievement** that the player does not have yet. */
    val Locked: ImageVector by lazy {
        strokeIcon("Locked", strokeWidth = 25.0f) {
            moveTo(80.0f, 117.0f)
            verticalLineTo(85.0f)
            arcToRelative(48.0f, 48.0f, 0.0f, false, true, 96.0f, 0.0f)
            verticalLineTo(117.0f)
            moveTo(59.0f, 117.0f)
            horizontalLineTo(197.0f)
            verticalLineTo(213.0f)
            horizontalLineTo(59.0f)
            close()
        }
    }

    /** A **Territory** that reached its **Milestone**. */
    val Flag: ImageVector by lazy {
        strokeIcon("Flag", strokeWidth = 23.5f) {
            moveTo(64.0f, 224.0f)
            lineTo(64.0f, 43.0f)
            moveTo(64.0f, 53.0f)
            lineTo(181.0f, 53.0f)
            lineTo(155.0f, 96.0f)
            lineTo(181.0f, 139.0f)
            lineTo(64.0f, 139.0f)
        }
    }

    /** A **Territory** that reached its **Claim**. */
    val Crown: ImageVector by lazy {
        strokeIcon("Crown", strokeWidth = 23.5f) {
            moveTo(43.0f, 192.0f)
            lineTo(213.0f, 192.0f)
            moveTo(48.0f, 155.0f)
            lineTo(37.0f, 75.0f)
            lineTo(91.0f, 112.0f)
            lineTo(128.0f, 53.0f)
            lineTo(165.0f, 112.0f)
            lineTo(219.0f, 75.0f)
            lineTo(208.0f, 155.0f)
            close()
        }
    }

    /** An unlocked **Achievement**, or rewards waiting on Explore. */
    val Star: ImageVector by lazy {
        strokeIcon("Star", strokeWidth = 23.5f) {
            moveTo(128.0f, 43.0f)
            lineTo(154.0f, 97.0f)
            lineTo(213.0f, 105.0f)
            lineTo(170.0f, 145.0f)
            lineTo(181.0f, 204.0f)
            lineTo(128.0f, 175.0f)
            lineTo(75.0f, 204.0f)
            lineTo(86.0f, 145.0f)
            lineTo(43.0f, 105.0f)
            lineTo(102.0f, 97.0f)
            close()
        }
    }

    /** A **Ride** that did not count. */
    val Minus: ImageVector by lazy {
        strokeIcon("Minus", strokeWidth = 23.5f) {
            moveTo(64.0f, 128.0f)
            lineTo(192.0f, 128.0f)
        }
    }
}

private fun PathBuilder.dot(x: Float, y: Float, radius: Float = 14.0f) {
    moveTo(x - radius, y)
    arcToRelative(radius, radius, 0.0f, true, true, 2 * radius, 0.0f)
    arcToRelative(radius, radius, 0.0f, true, true, -2 * radius, 0.0f)
    close()
}

private fun strokeIcon(
    name: String,
    strokeWidth: Float,
    block: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 256f,
    viewportHeight = 256f,
).path(
    stroke = SolidColor(Color.Black),
    strokeLineWidth = strokeWidth,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
    pathBuilder = block,
).build()

private fun phosphorLightIcon(
    name: String,
    block: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 256f,
    viewportHeight = 256f,
).apply {
    path(
        fill = SolidColor(Color.Black),
        stroke = null,
        strokeLineWidth = 0f,
        strokeLineCap = StrokeCap.Butt,
        strokeLineJoin = StrokeJoin.Miter,
        strokeLineMiter = 4f,
        pathFillType = PathFillType.NonZero,
        pathBuilder = block,
    )
}.build()
