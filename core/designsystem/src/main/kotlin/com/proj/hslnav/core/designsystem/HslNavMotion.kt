package com.proj.hslnav.core.designsystem

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * Calm transit-safe motion constants from `hslnav-mobile-craft`:
 * zero bounce, fast routine state transitions, and reduced-motion compliance.
 */
object HslNavMotion {
    const val RoutineDurationMs = 180
    const val LivePulseDurationMs = 1200
    const val PressScale = 0.98f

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
