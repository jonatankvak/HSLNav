import java.io.StringReader
import java.util.Properties
import org.gradle.api.Project

internal data class AppVersion(
    val code: Int,
    val name: String,
)

internal fun Project.resolveAppVersion(): AppVersion {
    val versionPropertiesText = providers
        .fileContents(layout.projectDirectory.file("version.properties"))
        .asText
        .orNull
        ?: error("Missing ${project.path}/version.properties")
    val versionProperties = Properties().apply {
        StringReader(versionPropertiesText).use(::load)
    }

    val versionCode = versionProperties.getProperty("VERSION_CODE")?.trim()?.toIntOrNull()
        ?: error("${project.path}/version.properties must define an integer VERSION_CODE")
    require(versionCode > 0) {
        "${project.path}/version.properties VERSION_CODE must be positive, was $versionCode"
    }

    val versionNameBase = versionProperties.getProperty("VERSION_NAME")?.trim()
        ?.takeUnless(String::isBlank)
        ?: error("${project.path}/version.properties must define a non-blank VERSION_NAME")

    val shortSha = resolveGitShortSha()
    return AppVersion(
        code = versionCode,
        name = "$versionNameBase-$versionCode-$shortSha",
    )
}

private fun Project.resolveGitShortSha(): String {
    val execOutput = providers.exec {
        workingDir(rootProject.layout.projectDirectory.asFile)
        commandLine("git", "rev-parse", "--short=7", "HEAD")
        isIgnoreExitValue = true
    }
    return if (execOutput.result.map { it.exitValue }.get() == 0) {
        execOutput.standardOutput.asText.get().trim().ifBlank { "nogit" }
    } else {
        "nogit"
    }
}
