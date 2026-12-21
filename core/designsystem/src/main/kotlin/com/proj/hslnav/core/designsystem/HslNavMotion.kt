package com.proj.hslnav.core.designsystem

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * Pure-Compose motion constants and spring specs for **Helsinki Street Tactile** (`DESIGN.md` §6):
 * tactile press physics, living map pulse timings, snappy sheet/filter springs, and full Android
 * Reduced Motion compliance.
 */
object HslNavMotion {
    const val RoutineDurationMs = 180
    const val ChipFillDurationMs = 220
    const val LivePulseDurationMs = 1200
    const val UserPuckPulseDurationMs = 1800
    const val NearbyGlintDurationMs = 2400
    const val PressScale = 0.98f

    fun <T> tactilePressSpring() = spring<T>(
        dampingRatio = 0.7f,
        stiffness = 900f,
    )

    fun <T> tactileReleaseSpring() = spring<T>(
        dampingRatio = 0.55f,
        stiffness = 700f,
    )

    fun <T> snappyTransitionSpring() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = 420f,
    )

    fun <T> chipPopSpring() = spring<T>(
        dampingRatio = 0.55f,
        stiffness = 650f,
    )

    fun <T> noBounceSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
}

/**
 * Returns `true` when Android system animations are disabled (`ANIMATOR_DURATION_SCALE == 0f`).
 */
@Composable
fun rememberReducedMotionEnabled(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}
