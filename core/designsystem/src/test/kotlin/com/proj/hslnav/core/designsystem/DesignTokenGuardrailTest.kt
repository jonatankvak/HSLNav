package com.proj.hslnav.core.designsystem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated token guardrails enforcing `DESIGN.md` rules:
 * 1. Reject raw `Color(0x...)` literals in production Kotlin sources outside `:core:designsystem`.
 * 2. Reject `secondaryContainer` / `tertiaryContainer` (and their `on*` counterparts) in `:feature:*`
 *    and `:app`.
 */
class DesignTokenGuardrailTest {

    @Test
    fun scanner_rejectsRawColorLiteralsOutsideDesignSystem() {
        val violations = DesignTokenGuardrailScanner.scanSource(
            relativePath = "feature/journey/src/main/kotlin/ExampleScreen.kt",
            content = """
                package com.proj.hslnav.feature.journey
                import androidx.compose.ui.graphics.Color
                // Color(0xFF123456) in comments should be ignored
                val bad = Color(0xFF087A55)
            """.trimIndent(),
        )

        assertEquals(1, violations.size)
        assertTrue(violations.single().contains("Raw Color(0x...)"))
        assertTrue(violations.single().contains(":4:"))
    }

    @Test
    fun scanner_rejectsSecondaryAndTertiaryContainerInFeatures() {
        val violations = DesignTokenGuardrailScanner.scanSource(
            relativePath = "feature/profile/src/main/kotlin/ProfileScreen.kt",
            content = """
                package com.proj.hslnav.feature.profile
                val a = MaterialTheme.colorScheme.secondaryContainer
                val b = MaterialTheme.colorScheme.tertiaryContainer
            """.trimIndent(),
        )

        assertEquals(2, violations.size)
        assertTrue(violations.any { it.contains("secondaryContainer") })
        assertTrue(violations.any { it.contains("tertiaryContainer") })
    }

    @Test
    fun scanner_allowsDesignSystemTokensAndTransparentColors() {
        val violations = DesignTokenGuardrailScanner.scanSource(
            relativePath = "feature/profile/src/main/kotlin/ProfileScreen.kt",
            content = """
                package com.proj.hslnav.feature.profile
                val accent = HslNavTheme.colors.accent
                val clear = Color.Transparent
                val unset = Color.Unspecified
            """.trimIndent(),
        )

        assertTrue("Expected no violations, got: $violations", violations.isEmpty())
    }

    @Test
    fun repository_conformsToDesignTokenGuardrails() {
        val repoRoot = findRepositoryRoot()
        val violations = DesignTokenGuardrailScanner.scanRepository(
            repoRoot = repoRoot,
            legacyRawColorAllowlist = LEGACY_RAW_COLOR_ALLOWLIST,
            cartographyPaletteFiles = DECOUPLED_CARTOGRAPHY_PALETTE_FILES,
            allowedDirectionAHexLiterals = LOCKED_DIRECTION_A_AND_POSITRON_HEXES,
        )

        assertTrue(
            buildString {
                appendLine("Design token guardrail violations found (${violations.size}):")
                violations.forEach { appendLine("  - $it") }
                appendLine("Use HslNavTheme.colors.* tokens from :core:designsystem instead.")
            },
            violations.isEmpty(),
        )
    }

    private fun findRepositoryRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) {
                return dir
            }
            dir = dir.parentFile
        }
        error("Could not locate HSLNav repository root containing settings.gradle.kts")
    }

    companion object {
        /**
         * Pre-migration legacy files that predated Direction A / parallel JON-8 work.
         * Shrink-only: remove each entry once migrated; never add new files here.
         */
        private val LEGACY_RAW_COLOR_ALLOWLIST = setOf(
            "feature/explore/src/main/kotlin/com/proj/hslnav/feature/explore/ExploreScreen.kt",
            "core/maps/src/main/kotlin/com/proj/hslnav/core/maps/TransitMap.kt",
        )

        /**
         * `:core:maps` is intentionally decoupled from `:core:designsystem` in module boundaries;
         * its default palette file may only reference locked Direction A or Positron hex values.
         */
        private val DECOUPLED_CARTOGRAPHY_PALETTE_FILES = setOf(
            "core/maps/src/main/kotlin/com/proj/hslnav/core/maps/TransitMapItem.kt",
        )

        private val LOCKED_DIRECTION_A_AND_POSITRON_HEXES = setOf(
            "0xFFF4F6F8", // canvas
            "0xFFFFFFFF", // surface / onAccent
            "0xFFECEFF2", // surfaceSubtle
            "0xFFDCE2E8", // hairline
            "0xFF141A21", // inkPrimary
            "0xFF495664", // inkSecondary
            "0xFF647281", // inkMuted
            "0xFF255773", // accent
            "0xFF1C445B", // accentPressed
            "0xFFE7F0F5", // accentSoft
            "0xFF1A4259", // accentOnSoft
            "0xFFB54434", // live
            "0xFFF9ECEA", // liveSoft
            "0xFF7F8D9B", // undiscoveredPin
            "0xFFF2F3F0", // OpenFreeMap Positron land
            "0xFFD9E1E8", // OpenFreeMap Positron water
        )
    }
}

internal object DesignTokenGuardrailScanner {

    private val rawColorRegex = Regex("""\bColor\s*\(\s*(0[xX][0-9a-fA-F_]+)""")
    private val bannedContainerRegex = Regex(
        """\b(secondaryContainer|onSecondaryContainer|tertiaryContainer|onTertiaryContainer)\b""",
    )
    private val blockCommentRegex = Regex("""/\*[\s\S]*?\*/""")
    private val lineCommentRegex = Regex("""//.*$""")

    fun scanRepository(
        repoRoot: File,
        legacyRawColorAllowlist: Set<String> = emptySet(),
        cartographyPaletteFiles: Set<String> = emptySet(),
        allowedDirectionAHexLiterals: Set<String> = emptySet(),
    ): List<String> {
        val sourceRoots = listOf("app", "feature", "core")
            .map { File(repoRoot, it) }
            .filter { it.isDirectory }

        val violations = mutableListOf<String>()
        sourceRoots.forEach { root ->
            root.walkTopDown()
                .filter { file ->
                    file.isFile &&
                        file.extension == "kt" &&
                        file.invariantSeparatorsPath.contains("/src/main/")
                }
                .forEach { file ->
                    val relativePath = file.relativeTo(repoRoot).invariantSeparatorsPath
                    violations += scanSource(
                        relativePath = relativePath,
                        content = file.readText(),
                        legacyRawColorAllowlist = legacyRawColorAllowlist,
                        cartographyPaletteFiles = cartographyPaletteFiles,
                        allowedDirectionAHexLiterals = allowedDirectionAHexLiterals,
                    )
                }
        }
        return violations.sorted()
    }

    fun scanSource(
        relativePath: String,
        content: String,
        legacyRawColorAllowlist: Set<String> = emptySet(),
        cartographyPaletteFiles: Set<String> = emptySet(),
        allowedDirectionAHexLiterals: Set<String> = emptySet(),
    ): List<String> {
        val isDesignSystem = relativePath.startsWith("core/designsystem/")
        val isFeatureOrApp = relativePath.startsWith("feature/") || relativePath.startsWith("app/")

        val sanitized = stripBlockCommentsPreservingNewlines(content)
        val violations = mutableListOf<String>()

        sanitized.lines().forEachIndexed { index, rawLine ->
            val lineNumber = index + 1
            val codeLine = lineCommentRegex.replace(rawLine, "")

            if (!isDesignSystem && relativePath !in legacyRawColorAllowlist) {
                rawColorRegex.findAll(codeLine).forEach { match ->
                    val normalizedHex = match.groupValues[1].replace("_", "").uppercase()
                        .replace("0X", "0x")
                    val allowedInCartography = relativePath in cartographyPaletteFiles &&
                        normalizedHex in allowedDirectionAHexLiterals
                    if (!allowedInCartography) {
                        violations +=
                            "$relativePath:$lineNumber: Raw Color(0x...) literal '${match.value}' is forbidden outside :core:designsystem"
                    }
                }
            }

            if (isFeatureOrApp) {
                bannedContainerRegex.find(codeLine)?.let { match ->
                    violations +=
                        "$relativePath:$lineNumber: Material 3 '${match.value}' is forbidden in :feature:* / :app (use HslNavTheme.colors.*)"
                }
            }
        }

        return violations
    }

    private fun stripBlockCommentsPreservingNewlines(source: String): String =
        blockCommentRegex.replace(source) { match ->
            match.value.replace(Regex("""[^\n]"""), " ")
        }
}
