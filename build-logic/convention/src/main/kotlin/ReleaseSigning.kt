import com.android.build.api.dsl.ApplicationExtension
import java.io.File
import java.io.StringReader
import java.util.Properties
import org.gradle.api.Project

private const val KEYSTORE_PATH_KEY = "RELEASE_KEYSTORE_PATH"
private const val KEYSTORE_PASSWORD_KEY = "RELEASE_KEYSTORE_PASSWORD"
private const val KEY_ALIAS_KEY = "RELEASE_KEY_ALIAS"
private const val KEY_PASSWORD_KEY = "RELEASE_KEY_PASSWORD"

internal data class ReleaseSigningConfig(
    val storeFile: File,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
)

internal fun Project.configureReleaseSigning(extension: ApplicationExtension) {
    val releaseSigning = resolveReleaseSigningConfig() ?: return
    extension.signingConfigs {
        create("release") {
            storeFile = releaseSigning.storeFile
            storePassword = releaseSigning.storePassword
            keyAlias = releaseSigning.keyAlias
            keyPassword = releaseSigning.keyPassword
        }
    }
    extension.buildTypes {
        getByName("release") {
            signingConfig = extension.signingConfigs.getByName("release")
        }
    }
}

private fun Project.resolveReleaseSigningConfig(): ReleaseSigningConfig? {
    val localProperties = loadLocalProperties()
    val values = mapOf(
        KEYSTORE_PATH_KEY to signingConfigValue(KEYSTORE_PATH_KEY, localProperties),
        KEYSTORE_PASSWORD_KEY to signingConfigValue(KEYSTORE_PASSWORD_KEY, localProperties),
        KEY_ALIAS_KEY to signingConfigValue(KEY_ALIAS_KEY, localProperties),
        KEY_PASSWORD_KEY to signingConfigValue(KEY_PASSWORD_KEY, localProperties),
    )

    if (values.values.all { it == null }) {
        return null
    }

    val missing = values.filterValues { it == null }.keys
    if (missing.isNotEmpty()) {
        error("Incomplete release signing configuration; missing: ${missing.joinToString(", ")}")
    }

    return ReleaseSigningConfig(
        storeFile = rootProject.file(requireNotNull(values[KEYSTORE_PATH_KEY])),
        storePassword = requireNotNull(values[KEYSTORE_PASSWORD_KEY]),
        keyAlias = requireNotNull(values[KEY_ALIAS_KEY]),
        keyPassword = requireNotNull(values[KEY_PASSWORD_KEY]),
    )
}

private fun Project.loadLocalProperties(): Properties {
    val text = providers
        .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
        .asText
        .orNull
        ?: return Properties()
    return Properties().apply {
        StringReader(text).use(::load)
    }
}

private fun Project.signingConfigValue(
    name: String,
    localProperties: Properties,
): String? =
    providers.environmentVariable(name)
        .orElse(providers.gradleProperty(name))
        .orNull
        ?.trim()
        ?.takeUnless(String::isBlank)
        ?: localProperties.getProperty(name)?.trim()?.takeUnless(String::isBlank)
