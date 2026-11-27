package com.proj.hslnav.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HslNavColorContractTest {

    private val positronLand = Color(0xFFF2F3F0)
    private val positronWater = Color(0xFFD9E1E8)

    @Test
    fun directionA_paletteMatchesLocked15TokenHexContract() {
        val c = NordicSlateColors
        assertColorHex(0xFFF4F6F8, c.canvas, "canvas")
        assertColorHex(0xFFFFFFFF, c.surface, "surface")
        assertColorHex(0xFFECEFF2, c.surfaceSubtle, "surfaceSubtle")
        assertColorHex(0xFFDCE2E8, c.hairline, "hairline")
        assertColorHex(0xFF141A21, c.inkPrimary, "inkPrimary")
        assertColorHex(0xFF495664, c.inkSecondary, "inkSecondary")
        assertColorHex(0xFF647281, c.inkMuted, "inkMuted")
        assertColorHex(0xFF255773, c.accent, "accent")
        assertColorHex(0xFF1C445B, c.accentPressed, "accentPressed")
        assertColorHex(0xFFFFFFFF, c.onAccent, "onAccent")
        assertColorHex(0xFFE7F0F5, c.accentSoft, "accentSoft")
        assertColorHex(0xFF1A4259, c.accentOnSoft, "accentOnSoft")
        assertColorHex(0xFFB54434, c.live, "live")
        assertColorHex(0xFFF9ECEA, c.liveSoft, "liveSoft")
        assertColorHex(0xFF7F8D9B, c.undiscoveredPin, "undiscoveredPin")
    }

    @Test
    fun material3ColorScheme_mapsConservativelyWithZeroMultiHueContainers() {
        val colors = NordicSlateColors
        val scheme = hslNavLightColorScheme(colors)

        assertEquals(colors.canvas, scheme.background)
        assertEquals(colors.inkPrimary, scheme.onBackground)
        assertEquals(colors.surface, scheme.surface)
        assertEquals(colors.inkPrimary, scheme.onSurface)
        assertEquals(colors.surfaceSubtle, scheme.surfaceVariant)
        assertEquals(colors.inkSecondary, scheme.onSurfaceVariant)
        assertEquals(colors.hairline, scheme.outline)
        assertEquals(colors.hairline, scheme.outlineVariant)
        assertEquals(colors.accent, scheme.primary)
        assertEquals(colors.onAccent, scheme.onPrimary)
        assertEquals(colors.accentSoft, scheme.primaryContainer)
        assertEquals(colors.accentOnSoft, scheme.onPrimaryContainer)
        assertEquals(colors.live, scheme.error)
        assertEquals(colors.liveSoft, scheme.errorContainer)
        assertEquals(Color.Transparent, scheme.surfaceTint)

        // Secondary and tertiary remain neutral slate — never green/violet/amber rainbow fills.
        assertEquals(colors.inkSecondary, scheme.secondary)
        assertEquals(colors.surfaceSubtle, scheme.secondaryContainer)
        assertEquals(colors.inkPrimary, scheme.onSecondaryContainer)
        assertEquals(colors.inkMuted, scheme.tertiary)
        assertEquals(colors.surfaceSubtle, scheme.tertiaryContainer)
        assertEquals(colors.inkPrimary, scheme.onTertiaryContainer)
    }

    @Test
    fun wcag21Contrast_meetsAllDesignMdAndOutdoorCartographyTargets() {
        val c = NordicSlateColors

        // Typographic inks on canvas and surface
        assertContrastAtLeast("inkPrimary on canvas", c.inkPrimary, c.canvas, 15.0)
        assertContrastAtLeast("inkPrimary on surface", c.inkPrimary, c.surface, 17.0)
        assertContrastAtLeast("inkSecondary on canvas", c.inkSecondary, c.canvas, 6.5)
        assertContrastAtLeast("inkSecondary on surface", c.inkSecondary, c.surface, 7.0)
        assertContrastAtLeast("inkMuted on canvas", c.inkMuted, c.canvas, 4.5)
        assertContrastAtLeast("inkMuted on surface", c.inkMuted, c.surface, 4.5)

        // Primary accent pairs
        assertContrastAtLeast("onAccent on accent", c.onAccent, c.accent, 7.0)
        assertContrastAtLeast("onAccent on accentPressed", c.onAccent, c.accentPressed, 7.0)
        assertContrastAtLeast("accent on canvas", c.accent, c.canvas, 7.0)
        assertContrastAtLeast("accent on surface", c.accent, c.surface, 7.0)
        assertContrastAtLeast("accentOnSoft on accentSoft", c.accentOnSoft, c.accentSoft, 7.0)

        // Live / destructive pairs
        assertContrastAtLeast("live on surface", c.live, c.surface, 4.5)
        assertContrastAtLeast("live on liveSoft", c.live, c.liveSoft, 4.5)

        // OpenFreeMap positron basemap contrast (land #F2F3F0, water #D9E1E8)
        assertContrastAtLeast("accent on Positron land", c.accent, positronLand, 5.5)
        assertContrastAtLeast("accent on Positron water", c.accent, positronWater, 5.5)
        assertContrastAtLeast("undiscoveredPin on surface", c.undiscoveredPin, c.surface, 3.0)
        assertContrastAtLeast("undiscoveredPin on Positron land", c.undiscoveredPin, positronLand, 3.0)
    }

    @Test
    fun typography_appliesTabularNumsAndClearScaleHierarchy() {
        assertEquals("tnum", HslNavTypography.bodyMedium.tabularNums().fontFeatureSettings)
        assertEquals("tnum", HslNavTypography.displaySmall.fontFeatureSettings)
        assertTrue(HslNavTypography.displaySmall.fontSize > HslNavTypography.headlineSmall.fontSize)
        assertTrue(HslNavTypography.headlineSmall.fontSize > HslNavTypography.titleMedium.fontSize)
        assertTrue(HslNavTypography.titleMedium.fontSize > HslNavTypography.bodyMedium.fontSize)
        assertTrue(HslNavTypography.bodyMedium.fontSize > HslNavTypography.labelSmall.fontSize)
    }

    private fun assertColorHex(expectedArgb: Long, actual: Color, tokenName: String) {
        assertEquals(
            "Token $tokenName must match locked Direction A hex",
            expectedArgb.toInt(),
            actual.toArgb(),
        )
    }

    private fun assertContrastAtLeast(
        pairName: String,
        foreground: Color,
        background: Color,
        minRatio: Double,
    ) {
        val measured = wcagContrastRatio(foreground, background)
        assertTrue(
            "Expected $pairName contrast >= $minRatio:1, but was ${"%.2f".format(measured)}:1",
            measured >= minRatio,
        )
    }

    private fun wcagContrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }
}
