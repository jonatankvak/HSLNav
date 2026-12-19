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
                val action = HslNavTheme.colors.action
                val clear = Color.Transparent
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

    private val rawColorRegex = Regex("""\bColor\s*\(\s*(0[xX][0-9a-fA-F_]+)""")
    private val bannedContainerRegex = Regex(
        """\b(secondaryContainer|onSecondaryContainer|tertiaryContainer|onTertiaryContainer)\b""",
    )
    private val blockCommentRegex = Regex("""/\*[\s\S]*?\*/""")
    private val lineCommentRegex = Regex("""//.*$""")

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

        val sanitized = stripBlockCommentsPreservingNewlines(content)
        val violations = mutableListOf<String>()

        sanitized.lines().forEachIndexed { index, rawLine ->
            val lineNumber = index + 1
            val codeLine = lineCommentRegex.replace(rawLine, "")

            if (!isDesignSystem) {
                rawColorRegex.findAll(codeLine).forEach { match ->
                    violations +=
                        "$relativePath:$lineNumber: Raw Color(0x...) literal '${match.value}' is forbidden outside :core:designsystem"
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
