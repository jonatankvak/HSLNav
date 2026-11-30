package com.proj.hslnav.core.designsystem

import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Light
import com.adamglin.phosphoricons.light.ArrowClockwise
import com.adamglin.phosphoricons.light.ArrowRight
import com.adamglin.phosphoricons.light.Check
import com.adamglin.phosphoricons.light.Compass
import com.adamglin.phosphoricons.light.Crosshair
import com.adamglin.phosphoricons.light.Train
import com.adamglin.phosphoricons.light.User
import com.adamglin.phosphoricons.light.X

/**
 * App icon set backed by Phosphor Icons (Light weight). Features use these aliases instead of
 * importing Phosphor directly, so the icon family can be swapped in one place.
 */
object HslNavIcons {
    val Explore: ImageVector get() = PhosphorIcons.Light.Compass
    val Journeys: ImageVector get() = PhosphorIcons.Light.Train
    val Profile: ImageVector get() = PhosphorIcons.Light.User
    val Check: ImageVector get() = PhosphorIcons.Light.Check
    val ArrowForward: ImageVector get() = PhosphorIcons.Light.ArrowRight
    val Recenter: ImageVector get() = PhosphorIcons.Light.Crosshair
    val Close: ImageVector get() = PhosphorIcons.Light.X
    val Retry: ImageVector get() = PhosphorIcons.Light.ArrowClockwise
}
