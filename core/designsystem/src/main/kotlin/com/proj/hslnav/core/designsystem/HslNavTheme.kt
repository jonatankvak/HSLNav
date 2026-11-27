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
 * Locked 15-token similar-tone color contract for HSLNav (**Direction A — Nordic Slate & Baltic Mist**).
 *
 * Calibrated against OpenFreeMap `positron` (`land #F2F3F0`, `water #D9E1E8`) under a 90 / 8 / 2
 * chromatic budget: ~90% low-chroma slate neutrals, ~8% inks and `1.dp` hairlines, ~2–5% single
 * Baltic blue-slate accent (`#255773`).
 *
 * Feature modules must consume [HslNavTheme.colors] rather than raw `Color(0x...)` literals or
 * Material 3 `secondaryContainer` / `tertiaryContainer` fills.
 */
@Immutable
data class HslNavColors(
    /** Screen background for non-map surfaces (`#F4F6F8`). */
    val canvas: Color,
    /** Elevated sheet/card fill and map pin halo/casing (`#FFFFFF`). */
    val surface: Color,
    /** Inactive chip, progress track, and secondary neutral fill (`#ECEFF2`). */
    val surfaceSubtle: Color,
    /** `1.dp` structural borders and list dividers (`#DCE2E8`). */
    val hairline: Color,
    /** Primary headings, labels, and key metrics (`#141A21`). */
    val inkPrimary: Color,
    /** Body copy, subtitles, and secondary icons (`#495664`). */
    val inkSecondary: Color,
    /** Captions, metadata, placeholders, and inactive tabs (`#647281`). */
    val inkMuted: Color,
    /** Single primary CTA, discovered pins, journey trail, territory fills, progress fill (`#255773`). */
    val accent: Color,
    /** Pressed state of the primary accent (`#1C445B`). */
    val accentPressed: Color,
    /** Text and icons rendered on [accent] or [accentPressed] (`#FFFFFF`). */
    val onAccent: Color,
    /** Selected filter chip and quiet reward/XP chip fill (`#E7F0F5`). */
    val accentSoft: Color,
    /** Text and icons rendered on [accentSoft] (`#1A4259`). */
    val accentOnSoft: Color,
    /** `8.dp` pulsing live recording dot and destructive confirmation text only (`#B54434`). */
    val live: Color,
    /** Optional subtle confirmation surface for destructive dialogs only (`#F9ECEA`). */
    val liveSoft: Color,
    /** Hollow undiscovered stop stroke (`1.5.dp` on [surface] center) and unchecked control border (`#7F8D9B`). */
    val undiscoveredPin: Color,
)

/**
 * Locked Direction A — Nordic Slate & Baltic Mist palette from `DESIGN.md`.
 */
val NordicSlateColors = HslNavColors(
    canvas = Color(0xFFF4F6F8),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFECEFF2),
    hairline = Color(0xFFDCE2E8),
    inkPrimary = Color(0xFF141A21),
    inkSecondary = Color(0xFF495664),
    inkMuted = Color(0xFF647281),
    accent = Color(0xFF255773),
    accentPressed = Color(0xFF1C445B),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFE7F0F5),
    accentOnSoft = Color(0xFF1A4259),
    live = Color(0xFFB54434),
    liveSoft = Color(0xFFF9ECEA),
    undiscoveredPin = Color(0xFF7F8D9B),
)

val LocalHslNavColors = staticCompositionLocalOf { NordicSlateColors }

/**
 * Maps Material 3 color slots conservatively onto Direction A so standard M3 widgets inherit calm
 * Nordic slate tones with zero multi-hue `secondaryContainer` / `tertiaryContainer` fills or tonal
 * surface tinting.
 */
fun hslNavLightColorScheme(colors: HslNavColors = NordicSlateColors): ColorScheme = lightColorScheme(
    primary = colors.accent,
    onPrimary = colors.onAccent,
    primaryContainer = colors.accentSoft,
    onPrimaryContainer = colors.accentOnSoft,
    inversePrimary = colors.accentSoft,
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
    onError = colors.surface,
    errorContainer = colors.liveSoft,
    onErrorContainer = colors.live,
    outline = colors.hairline,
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
    colors: HslNavColors = NordicSlateColors,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalHslNavColors provides colors) {
        MaterialTheme(
            colorScheme = hslNavLightColorScheme(colors),
            typography = HslNavTypography,
            shapes = HslNavShapes,
            content = content,
        )
    }
}
