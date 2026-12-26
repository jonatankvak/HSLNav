package com.proj.hslnav.core.designsystem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated token guardrails enforcing `DESIGN.md` rules:
 * 1. Reject raw `Color(...)` constructor literals and named `Color.*` palette colors (except
 *    `Color.Transparent`, `Color.TRANSPARENT`, and `Color.Unspecified`) in production Kotlin
 *    sources outside `:core:designsystem`.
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
        assertTrue(violations.single().contains("Raw Color(...)"))
        assertTrue(violations.single().contains(":4:"))
    }

    @Test
    fun scanner_rejectsNamedAndNumericColorLiteralsOutsideDesignSystem() {
        val violations = DesignTokenGuardrailScanner.scanSource(
            relativePath = "feature/journey/src/main/kotlin/ExampleScreen.kt",
            content = """
                package com.proj.hslnav.feature.journey
                val a = Color.Red
                val b = Color(1f, 0f, 0f)
                val c = Color(255, 0, 0)
            """.trimIndent(),
        )

        assertEquals(3, violations.size)
        assertTrue(violations.any { it.contains("Color.Red") })
        assertTrue(violations.any { it.contains("Color(1") })
        assertTrue(violations.any { it.contains("Color(255") })
    }

    @Test
    fun scanner_doesNotLetDoubleSlashInsideStringBlindRestOfLine() {
        val violations = DesignTokenGuardrailScanner.scanSource(
            relativePath = "core/maps/src/main/kotlin/ExampleMap.kt",
            content = """
                package com.proj.hslnav.core.maps
                val pair = "https://tiles.openfreemap.org/styles/liberty" to Color(0xFF123456)
                val named = "https://example.com" to Color.Blue
            """.trimIndent(),
        )

        assertEquals(2, violations.size)
        assertTrue(violations.any { it.contains(":2:") && it.contains("Color(0xFF123456") })
        assertTrue(violations.any { it.contains(":3:") && it.contains("Color.Blue") })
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
                val action = HslNavTheme.colors.action
                val clear = Color.Transparent
                val androidClear = Color.TRANSPARENT
                val unset = Color.Unspecified
            """.trimIndent(),
        )

        assertTrue("Expected no violations, got: $violations", violations.isEmpty())
    }

    @Test
    fun repository_conformsToDesignTokenGuardrails() {
        val repoRoot = findRepositoryRoot()
        val violations = DesignTokenGuardrailScanner.scanRepository(repoRoot = repoRoot)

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
}

internal object DesignTokenGuardrailScanner {

    private val rawColorConstructorRegex = Regex("""\bColor\s*\(\s*(?:0[xX][0-9a-fA-F_]+|\d+)""")
    private val namedColorRegex = Regex("""\bColor\.(?!Transparent\b|TRANSPARENT\b|Unspecified\b)[A-Z][A-Za-z_]*\b""")
    private val bannedContainerRegex = Regex(
        """\b(secondaryContainer|onSecondaryContainer|tertiaryContainer|onTertiaryContainer)\b""",
    )

    fun scanRepository(repoRoot: File): List<String> {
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
                    )
                }
        }
        return violations.sorted()
    }

    fun scanSource(
        relativePath: String,
        content: String,
    ): List<String> {
        val isDesignSystem = relativePath.startsWith("core/designsystem/")
        val isFeatureOrApp = relativePath.startsWith("feature/") || relativePath.startsWith("app/")

        val sanitized = stripCommentsAndStringsPreservingNewlines(content)
        val violations = mutableListOf<String>()

        sanitized.lines().forEachIndexed { index, codeLine ->
            val lineNumber = index + 1

            if (!isDesignSystem) {
                rawColorConstructorRegex.findAll(codeLine).forEach { match ->
                    violations +=
                        "$relativePath:$lineNumber: Raw Color(...) literal '${match.value}' is forbidden outside :core:designsystem"
                }
                namedColorRegex.findAll(codeLine).forEach { match ->
                    violations +=
                        "$relativePath:$lineNumber: Named color '${match.value}' is forbidden outside :core:designsystem"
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

    /**
     * Strips line comments, block comments (including nested Kotlin block comments), and string
     * literals while keeping newlines intact so line numbers stay exact and `//` inside URLs or
     * strings never blinds the rest of the line.
     */
    private fun stripCommentsAndStringsPreservingNewlines(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        while (i < source.length) {
            i = when {
                source.startsWith("\"\"\"", i) -> skipTripleQuotedString(source, i, out)
                source[i] == '"' -> skipQuotedString(source, i, out)
                source.startsWith("//", i) -> skipLineComment(source, i, out)
                source.startsWith("/*", i) -> skipBlockComment(source, i, out)
                else -> {
                    out.append(source[i])
                    i + 1
                }
            }
        }
        return out.toString()
    }

    private fun skipTripleQuotedString(source: String, start: Int, out: StringBuilder): Int {
        out.append("   ")
        var i = start + 3
        while (i < source.length && !source.startsWith("\"\"\"", i)) {
            out.append(if (source[i] == '\n') '\n' else ' ')
            i++
        }
        if (i < source.length) {
            out.append("   ")
            i += 3
        }
        return i
    }

    private fun skipQuotedString(source: String, start: Int, out: StringBuilder): Int {
        out.append(' ')
        var i = start + 1
        while (i < source.length && source[i] != '"' && source[i] != '\n') {
            if (source[i] == '\\' && i + 1 < source.length) {
                out.append("  ")
                i += 2
            } else {
                out.append(' ')
                i++
            }
        }
        if (i < source.length && source[i] == '"') {
            out.append(' ')
            i++
        }
        return i
    }

    private fun skipLineComment(source: String, start: Int, out: StringBuilder): Int {
        var i = start
        while (i < source.length && source[i] != '\n') {
            out.append(' ')
            i++
        }
        return i
    }

    private fun skipBlockComment(source: String, start: Int, out: StringBuilder): Int {
        var depth = 1
        out.append("  ")
        var i = start + 2
        while (i < source.length && depth > 0) {
            when {
                source.startsWith("/*", i) -> {
                    depth++
                    out.append("  ")
                    i += 2
                }
                source.startsWith("*/", i) -> {
                    depth--
                    out.append("  ")
                    i += 2
                }
                else -> {
                    out.append(if (source[i] == '\n') '\n' else ' ')
                    i++
                }
            }
        }
        return i
    }
}
