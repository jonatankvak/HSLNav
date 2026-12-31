package com.helstop.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.helstop.core.model.TransitMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HelStopColorContractTest {

    @Test
    fun helsinkiStreetTactile_paletteMatchesDesignMdHexContract() {
        val c = HelsinkiStreetTactileColors
        // Structural neutrals & inks
        assertColorHex(0xFFF6F4EE, c.canvas, "canvas")
        assertColorHex(0xFFFFFFFF, c.surface, "surface")
        assertColorHex(0xFFEAE6DC, c.surfaceSubtle, "surfaceSubtle")
        assertColorHex(0xFFD4CFC4, c.hairline, "hairline")
        assertColorHex(0xFF14191F, c.borderStrong, "borderStrong")
        assertColorHex(0xFF14191F, c.inkPrimary, "inkPrimary")
        assertColorHex(0xFF444D57, c.inkSecondary, "inkSecondary")
        assertColorHex(0xFF5C6670, c.inkMuted, "inkMuted")

        // Primary action (Tram Green)
        assertColorHex(0xFF008552, c.action, "action")
        assertColorHex(0xFF006B42, c.actionPressed, "actionPressed")
        assertColorHex(0xFFFFFFFF, c.onAction, "onAction")
        assertColorHex(0xFFDFF3EA, c.actionSoft, "actionSoft")
        assertColorHex(0xFF005936, c.actionOnSoft, "actionOnSoft")

        // Authentic HSL modes
        assertColorHex(0xFFFF6319, c.modeMetro, "modeMetro")
        assertColorHex(0xFF14191F, c.onModeMetro, "onModeMetro")
        assertColorHex(0xFFFFE8DC, c.modeMetroSoft, "modeMetroSoft")
        assertColorHex(0xFF9E3500, c.modeMetroOnSoft, "modeMetroOnSoft")

        assertColorHex(0xFF008552, c.modeTram, "modeTram")
        assertColorHex(0xFFFFFFFF, c.onModeTram, "onModeTram")
        assertColorHex(0xFFDFF3EA, c.modeTramSoft, "modeTramSoft")
        assertColorHex(0xFF005936, c.modeTramOnSoft, "modeTramOnSoft")

        assertColorHex(0xFF006CB5, c.modeBus, "modeBus")
        assertColorHex(0xFFFFFFFF, c.onModeBus, "onModeBus")
        assertColorHex(0xFFDFF0FC, c.modeBusSoft, "modeBusSoft")
        assertColorHex(0xFF004B80, c.modeBusOnSoft, "modeBusOnSoft")

        assertColorHex(0xFF7D3B8A, c.modeRail, "modeRail")
        assertColorHex(0xFFFFFFFF, c.onModeRail, "onModeRail")
        assertColorHex(0xFFF1E3F5, c.modeRailSoft, "modeRailSoft")
        assertColorHex(0xFF5A2466, c.modeRailOnSoft, "modeRailOnSoft")

        assertColorHex(0xFF00B9E4, c.modeFerry, "modeFerry")
        assertColorHex(0xFF14191F, c.onModeFerry, "onModeFerry")
        assertColorHex(0xFFDCF6FC, c.modeFerrySoft, "modeFerrySoft")
        assertColorHex(0xFF005E75, c.modeFerryOnSoft, "modeFerryOnSoft")

        // Rewards, live & map neutral
        assertColorHex(0xFFFFB800, c.reward, "reward")
        assertColorHex(0xFF14191F, c.onReward, "onReward")
        assertColorHex(0xFFCC9300, c.rewardLip, "rewardLip")
        assertColorHex(0xFFFFF3CC, c.rewardSoft, "rewardSoft")
        assertColorHex(0xFF7A5200, c.rewardOnSoft, "rewardOnSoft")

        assertColorHex(0xFFD93829, c.live, "live")
        assertColorHex(0xFFFFFFFF, c.onLive, "onLive")
        assertColorHex(0xFFA8261B, c.liveLip, "liveLip")
        assertColorHex(0xFFFCE5E3, c.liveSoft, "liveSoft")
        assertColorHex(0xFFA32217, c.liveOnSoft, "liveOnSoft")

        assertColorHex(0xFF6E7782, c.undiscoveredPin, "undiscoveredPin")
    }

    @Test
    fun colorSchemeBridge_mapsCleanlyOntoCustomTokensWithoutRogueContainers() {
        val colors = HelsinkiStreetTactileColors
        val scheme = helStopLightColorScheme(colors)

        assertEquals(colors.canvas, scheme.background)
        assertEquals(colors.inkPrimary, scheme.onBackground)
        assertEquals(colors.surface, scheme.surface)
        assertEquals(colors.inkPrimary, scheme.onSurface)
        assertEquals(colors.surfaceSubtle, scheme.surfaceVariant)
        assertEquals(colors.inkSecondary, scheme.onSurfaceVariant)
        assertEquals(colors.borderStrong, scheme.outline)
        assertEquals(colors.hairline, scheme.outlineVariant)
        assertEquals(colors.action, scheme.primary)
        assertEquals(colors.onAction, scheme.onPrimary)
        assertEquals(colors.actionSoft, scheme.primaryContainer)
        assertEquals(colors.actionOnSoft, scheme.onPrimaryContainer)
        assertEquals(colors.live, scheme.error)
        assertEquals(colors.onLive, scheme.onError)
        assertEquals(colors.liveSoft, scheme.errorContainer)
        assertEquals(colors.liveOnSoft, scheme.onErrorContainer)
        assertEquals(Color.Transparent, scheme.surfaceTint)

        assertEquals(colors.surfaceSubtle, scheme.secondaryContainer)
        assertEquals(colors.inkPrimary, scheme.onSecondaryContainer)
        assertEquals(colors.surfaceSubtle, scheme.tertiaryContainer)
        assertEquals(colors.inkPrimary, scheme.onTertiaryContainer)
    }

    @Test
    fun wcag21Contrast_meetsAllHelsinkiStreetTactileTargets() {
        val c = HelsinkiStreetTactileColors

        // Structural inks
        assertContrastAtLeast("inkPrimary on canvas", c.inkPrimary, c.canvas, 15.0)
        assertContrastAtLeast("inkPrimary on surface", c.inkPrimary, c.surface, 17.0)
        assertContrastAtLeast("inkSecondary on canvas", c.inkSecondary, c.canvas, 7.0)
        assertContrastAtLeast("inkSecondary on surface", c.inkSecondary, c.surface, 7.5)
        assertContrastAtLeast("inkMuted on canvas", c.inkMuted, c.canvas, 4.5)
        assertContrastAtLeast("inkMuted on surfaceSubtle", c.inkMuted, c.surfaceSubtle, 4.5)

        // Primary Tram Green action
        assertContrastAtLeast("onAction on action", c.onAction, c.action, 4.5)
        assertContrastAtLeast("onAction on actionPressed", c.onAction, c.actionPressed, 6.0)
        assertContrastAtLeast("actionOnSoft on actionSoft", c.actionOnSoft, c.actionSoft, 7.0)

        // Authentic HSL modes — solid + soft WCAG AA
        assertContrastAtLeast("onModeMetro on modeMetro", c.onModeMetro, c.modeMetro, 4.5)
        assertContrastAtLeast("modeMetroOnSoft on modeMetroSoft", c.modeMetroOnSoft, c.modeMetroSoft, 4.5)
        assertContrastAtLeast("onModeTram on modeTram", c.onModeTram, c.modeTram, 4.5)
        assertContrastAtLeast("modeTramOnSoft on modeTramSoft", c.modeTramOnSoft, c.modeTramSoft, 4.5)
        assertContrastAtLeast("onModeBus on modeBus", c.onModeBus, c.modeBus, 4.5)
        assertContrastAtLeast("modeBusOnSoft on modeBusSoft", c.modeBusOnSoft, c.modeBusSoft, 4.5)
        assertContrastAtLeast("onModeRail on modeRail", c.onModeRail, c.modeRail, 4.5)
        assertContrastAtLeast("modeRailOnSoft on modeRailSoft", c.modeRailOnSoft, c.modeRailSoft, 4.5)
        assertContrastAtLeast("onModeFerry on modeFerry", c.onModeFerry, c.modeFerry, 4.5)
        assertContrastAtLeast("modeFerryOnSoft on modeFerrySoft", c.modeFerryOnSoft, c.modeFerrySoft, 4.5)

        // Reward Gold & Live Coral & Undiscovered Pin
        assertContrastAtLeast("onReward on reward", c.onReward, c.reward, 9.5)
        assertContrastAtLeast("rewardOnSoft on rewardSoft", c.rewardOnSoft, c.rewardSoft, 4.5)
        assertContrastAtLeast("rewardOnSoft on canvas", c.rewardOnSoft, c.canvas, 4.5)
        assertContrastAtLeast("onLive on live", c.onLive, c.live, 4.5)
        assertContrastAtLeast("liveOnSoft on liveSoft", c.liveOnSoft, c.liveSoft, 4.5)
        assertContrastAtLeast("undiscoveredPin on surface", c.undiscoveredPin, c.surface, 4.5)
        assertContrastAtLeast("undiscoveredPin on canvas", c.undiscoveredPin, c.canvas, 4.0)
    }

    @Test
    fun modeColors_resolvesEveryTransitModeWithValidWcagContrast() {
        val c = HelsinkiStreetTactileColors
        val expectedSpecs = mapOf(
            TransitMode.METRO to HslModeColorSpec(c.modeMetro, c.onModeMetro, c.modeMetroSoft, c.modeMetroOnSoft),
            TransitMode.TRAM to HslModeColorSpec(c.modeTram, c.onModeTram, c.modeTramSoft, c.modeTramOnSoft),
            TransitMode.BUS to HslModeColorSpec(c.modeBus, c.onModeBus, c.modeBusSoft, c.modeBusOnSoft),
            TransitMode.COMMUTER_RAIL to HslModeColorSpec(c.modeRail, c.onModeRail, c.modeRailSoft, c.modeRailOnSoft),
            TransitMode.FERRY to HslModeColorSpec(c.modeFerry, c.onModeFerry, c.modeFerrySoft, c.modeFerryOnSoft),
            TransitMode.OTHER to HslModeColorSpec(c.action, c.onAction, c.actionSoft, c.actionOnSoft),
        )

        assertEquals(TransitMode.entries.toSet(), expectedSpecs.keys)
        TransitMode.entries.forEach { mode ->
            val actual = c.modeColors(mode)
            assertEquals("modeColors($mode) must match expected token triplet", expectedSpecs[mode], actual)
            assertContrastAtLeast("${mode.name} onFill on fill", actual.onFill, actual.fill, 4.5)
            assertContrastAtLeast("${mode.name} onSoft on soft", actual.onSoft, actual.soft, 4.5)
        }
    }

    @Test
    fun typography_usesBundledFontsTabularNumsAndClearScaleHierarchy() {
        assertEquals(SpaceGroteskFontFamily, HelStopTypography.displaySmall.fontFamily)
        assertEquals(SpaceGroteskFontFamily, HelStopTypography.headlineSmall.fontFamily)
        assertEquals(SpaceGroteskFontFamily, HelStopTypography.labelLarge.fontFamily)
        assertEquals(PlusJakartaSansFontFamily, HelStopTypography.titleSmall.fontFamily)
        assertEquals(PlusJakartaSansFontFamily, HelStopTypography.bodyMedium.fontFamily)
        assertEquals(PlusJakartaSansFontFamily, HelStopTypography.labelSmall.fontFamily)
        assertEquals("tnum", HelStopTypography.bodyMedium.tabularNums().fontFeatureSettings)
        assertEquals("tnum", HelStopTypography.displaySmall.fontFeatureSettings)
        assertTrue(HelStopTypography.displaySmall.fontSize > HelStopTypography.headlineSmall.fontSize)
        assertTrue(HelStopTypography.headlineSmall.fontSize > HelStopTypography.titleLarge.fontSize)
        assertTrue(HelStopTypography.titleLarge.fontSize > HelStopTypography.titleMedium.fontSize)
        assertTrue(HelStopTypography.titleMedium.fontSize > HelStopTypography.bodyMedium.fontSize)
        assertTrue(HelStopTypography.bodyMedium.fontSize > HelStopTypography.labelSmall.fontSize)
    }

    private fun assertColorHex(expectedArgb: Long, actual: Color, tokenName: String) {
        assertEquals(
            "Token $tokenName must match locked Helsinki Street Tactile hex",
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
