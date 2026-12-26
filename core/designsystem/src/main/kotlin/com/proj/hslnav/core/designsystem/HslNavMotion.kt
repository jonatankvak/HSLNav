package com.proj.hslnav.core.designsystem

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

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
 * Provided once by [HslNavTheme] and refreshed on lifecycle resume so components avoid
 * per-composable `Settings.Global` Binder IPC lookups.
 */
val LocalReducedMotionEnabled = staticCompositionLocalOf { false }

/**
 * Returns `true` when Android system animations are disabled (`ANIMATOR_DURATION_SCALE == 0f`).
 */
@Composable
@ReadOnlyComposable
fun rememberReducedMotionEnabled(): Boolean = LocalReducedMotionEnabled.current

@Composable
internal fun observeSystemReducedMotionEnabled(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var reducedMotion by remember(context) {
        mutableStateOf(readSystemReducedMotionEnabled(context))
    }
    DisposableEffect(context, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reducedMotion = readSystemReducedMotionEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    return reducedMotion
}

private fun readSystemReducedMotionEnabled(context: Context): Boolean {
    val scale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }.getOrDefault(1f)
    return scale == 0f
}
