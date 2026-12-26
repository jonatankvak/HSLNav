package com.proj.hslnav.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic color triplet for an authentic Helsinki HSL transport mode, enforcing the mandatory
 * ink-on-color contrast rule from `DESIGN.md`:
 * - Bright fills (Metro, Ferry) pair with dark asphalt ink (`#14191F`).
 * - Deep fills (Tram, Bus, Rail) pair with pure white ink (`#FFFFFF`).
 * - Text on soft containers or daylight canvas uses darkened `*OnSoft` tokens.
 */
@Immutable
data class HslModeColorSpec(
    val fill: Color,
    val onFill: Color,
    val soft: Color,
    val onSoft: Color,
)

/**
 * Design-system transport-mode tones decoupled from `:core:model` to preserve strict Gradle
 * module boundaries (`:core:designsystem` has zero project dependencies).
 */
enum class HslNavModeTone {
    Metro,
    Tram,
    Bus,
    Rail,
    Ferry,
    Default,
}

enum class HslNavButtonVariant {
    Action,
    Live,
    Surface,
}

/**
 * Custom **Helsinki Street Tactile** daylight color contract from `DESIGN.md` and Figma
 * `v2 — Helsinki Street Tactile` (`node-id=62-2`).
 *
 * Feature modules must consume [HslNavTheme.colors] rather than raw `Color(0x...)` literals or
 * Material 3 `secondaryContainer` / `tertiaryContainer` fills.
 */
@Immutable
data class HslNavColors(
    // Structural neutrals & inks
    val canvas: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val hairline: Color,
    val borderStrong: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,

    // Primary action (Vibrant Helsinki Tram Green)
    val action: Color,
    val actionPressed: Color,
    val onAction: Color,
    val actionSoft: Color,
    val actionOnSoft: Color,

    // Authentic HSL transit modes
    val modeMetro: Color,
    val onModeMetro: Color,
    val modeMetroSoft: Color,
    val modeMetroOnSoft: Color,
    val modeTram: Color,
    val onModeTram: Color,
    val modeTramSoft: Color,
    val modeTramOnSoft: Color,
    val modeBus: Color,
    val onModeBus: Color,
    val modeBusSoft: Color,
    val modeBusOnSoft: Color,
    val modeRail: Color,
    val onModeRail: Color,
    val modeRailSoft: Color,
    val modeRailOnSoft: Color,
    val modeFerry: Color,
    val onModeFerry: Color,
    val modeFerrySoft: Color,
    val modeFerryOnSoft: Color,

    // Rewards (Electric Gold), Live Recording (Coral), and Map Neutral
    val reward: Color,
    val onReward: Color,
    val rewardLip: Color,
    val rewardSoft: Color,
    val rewardOnSoft: Color,
    val live: Color,
    val onLive: Color,
    val liveLip: Color,
    val liveSoft: Color,
    val liveOnSoft: Color,
    val undiscoveredPin: Color,
) {
    /** Resolves the authentic HSL color triplet for [tone]. */
    fun modeColors(tone: HslNavModeTone): HslModeColorSpec = when (tone) {
        HslNavModeTone.Metro -> HslModeColorSpec(
            fill = modeMetro,
            onFill = onModeMetro,
            soft = modeMetroSoft,
            onSoft = modeMetroOnSoft,
        )
        HslNavModeTone.Tram -> HslModeColorSpec(
            fill = modeTram,
            onFill = onModeTram,
            soft = modeTramSoft,
            onSoft = modeTramOnSoft,
        )
        HslNavModeTone.Bus -> HslModeColorSpec(
            fill = modeBus,
            onFill = onModeBus,
            soft = modeBusSoft,
            onSoft = modeBusOnSoft,
        )
        HslNavModeTone.Rail -> HslModeColorSpec(
            fill = modeRail,
            onFill = onModeRail,
            soft = modeRailSoft,
            onSoft = modeRailOnSoft,
        )
        HslNavModeTone.Ferry -> HslModeColorSpec(
            fill = modeFerry,
            onFill = onModeFerry,
            soft = modeFerrySoft,
            onSoft = modeFerryOnSoft,
        )
        HslNavModeTone.Default -> HslModeColorSpec(
            fill = action,
            onFill = onAction,
            soft = actionSoft,
            onSoft = actionOnSoft,
        )
    }
}

/**
 * Locked **Helsinki Street Tactile** daylight palette from `DESIGN.md`.
 */
val HelsinkiStreetTactileColors = HslNavColors(
    canvas = Color(0xFFF6F4EE),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFEAE6DC),
    hairline = Color(0xFFD4CFC4),
    borderStrong = Color(0xFF14191F),
    inkPrimary = Color(0xFF14191F),
    inkSecondary = Color(0xFF444D57),
    inkMuted = Color(0xFF5C6670),

    action = Color(0xFF008552),
    actionPressed = Color(0xFF006B42),
    onAction = Color(0xFFFFFFFF),
    actionSoft = Color(0xFFDFF3EA),
    actionOnSoft = Color(0xFF005936),

    modeMetro = Color(0xFFFF6319),
    onModeMetro = Color(0xFF14191F),
    modeMetroSoft = Color(0xFFFFE8DC),
    modeMetroOnSoft = Color(0xFF9E3500),
    modeTram = Color(0xFF008552),
    onModeTram = Color(0xFFFFFFFF),
    modeTramSoft = Color(0xFFDFF3EA),
    modeTramOnSoft = Color(0xFF005936),
    modeBus = Color(0xFF006CB5),
    onModeBus = Color(0xFFFFFFFF),
    modeBusSoft = Color(0xFFDFF0FC),
    modeBusOnSoft = Color(0xFF004B80),
    modeRail = Color(0xFF7D3B8A),
    onModeRail = Color(0xFFFFFFFF),
    modeRailSoft = Color(0xFFF1E3F5),
    modeRailOnSoft = Color(0xFF5A2466),
    modeFerry = Color(0xFF00B9E4),
    onModeFerry = Color(0xFF14191F),
    modeFerrySoft = Color(0xFFDCF6FC),
    modeFerryOnSoft = Color(0xFF005E75),

    reward = Color(0xFFFFB800),
    onReward = Color(0xFF14191F),
    rewardLip = Color(0xFFCC9300),
    rewardSoft = Color(0xFFFFF3CC),
    rewardOnSoft = Color(0xFF7A5200),
    live = Color(0xFFD93829),
    onLive = Color(0xFFFFFFFF),
    liveLip = Color(0xFFA8261B),
    liveSoft = Color(0xFFFCE5E3),
    liveOnSoft = Color(0xFFA32217),
    undiscoveredPin = Color(0xFF6E7782),
)

val LocalHslNavColors = staticCompositionLocalOf { HelsinkiStreetTactileColors }

/**
 * Minimal Compose MaterialTheme bridge mapped cleanly onto [HelsinkiStreetTactileColors] so
 * structural scaffolds and text inherit our custom daylight tokens without tonal tinting or
 * unintended Material 3 container hues.
 */
fun hslNavLightColorScheme(colors: HslNavColors = HelsinkiStreetTactileColors): ColorScheme =
    lightColorScheme(
        primary = colors.action,
        onPrimary = colors.onAction,
        primaryContainer = colors.actionSoft,
        onPrimaryContainer = colors.actionOnSoft,
        inversePrimary = colors.actionSoft,
        secondary = colors.inkSecondary,
        onSecondary = colors.surface,
        secondaryContainer = colors.surfaceSubtle,
        onSecondaryContainer = colors.inkPrimary,
        tertiary = colors.inkMuted,
        onTertiary = colors.surface,
        tertiaryContainer = colors.surfaceSubtle,
        onTertiaryContainer = colors.inkPrimary,
        background = colors.canvas,
        onBackground = colors.inkPrimary,
        surface = colors.surface,
        onSurface = colors.inkPrimary,
        surfaceVariant = colors.surfaceSubtle,
        onSurfaceVariant = colors.inkSecondary,
        surfaceTint = Color.Transparent,
        inverseSurface = colors.inkPrimary,
        inverseOnSurface = colors.surface,
        error = colors.live,
        onError = colors.onLive,
        errorContainer = colors.liveSoft,
        onErrorContainer = colors.liveOnSoft,
        outline = colors.borderStrong,
        outlineVariant = colors.hairline,
        scrim = colors.inkPrimary,
        surfaceBright = colors.surface,
        surfaceDim = colors.canvas,
        surfaceContainerLowest = colors.surface,
        surfaceContainerLow = colors.canvas,
        surfaceContainer = colors.canvas,
        surfaceContainerHigh = colors.surfaceSubtle,
        surfaceContainerHighest = colors.surfaceSubtle,
    )

object HslNavTheme {
    val colors: HslNavColors
        @Composable
        @ReadOnlyComposable
        get() = LocalHslNavColors.current
}

@Composable
fun HslNavTheme(
    colors: HslNavColors = HelsinkiStreetTactileColors,
    content: @Composable () -> Unit,
) {
    val reducedMotionEnabled = observeSystemReducedMotionEnabled()
    CompositionLocalProvider(
        LocalHslNavColors provides colors,
        LocalReducedMotionEnabled provides reducedMotionEnabled,
    ) {
        MaterialTheme(
            colorScheme = hslNavLightColorScheme(colors),
            typography = HslNavTypography,
            shapes = HslNavShapes,
            content = content,
        )
    }
}
