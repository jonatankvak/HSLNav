import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import java.io.File
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jlleitschuh.gradle.ktlint.KtlintExtension

class HelStopCodeQualityConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jlleitschuh.gradle.ktlint")
        pluginManager.apply("dev.detekt")

        extensions.configure<KtlintExtension> {
            android.set(
                pluginManager.hasPlugin("com.android.application") ||
                    pluginManager.hasPlugin("com.android.library"),
            )
            filter {
                exclude { it.file.path.contains("${File.separator}build${File.separator}") }
            }
        }

        pluginManager.withPlugin("com.android.application") {
            extensions.configure<KtlintExtension> {
                android.set(true)
            }
        }
        pluginManager.withPlugin("com.android.library") {
            extensions.configure<KtlintExtension> {
                android.set(true)
            }
        }

        tasks
            .matching { it.name.contains("KotlinScript") }
            .configureEach { enabled = false }

        val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

        extensions.configure<DetektExtension> {
            buildUponDefaultConfig.set(true)
            allRules.set(false)
            config.setFrom(rootProject.file("config/detekt/detekt.yml"))
            // Not one of the default folders.
            source.from("src/testFixtures/kotlin")
            baseline.set(layout.projectDirectory.file("detekt-baseline.xml").asFile)
        }

        checkAndroidPractices()

        dependencies {
            add("detektPlugins", libs.findLibrary("compose-rules-detekt").get())
        }
    }
}

/** With type information: the main and debug sources on Android, main elsewhere. Not `src/release`. */
private val typeAwareDetektTasks = setOf("detektDebug", "detektMain")

/**
 * The plain `detekt` task has no type information and silently skips every rule that needs it, so it
 * also runs a type-aware task with those rules.
 */
private fun Project.checkAndroidPractices() {
    val generatedSources = "${File.separator}build${File.separator}generated${File.separator}"
    tasks.withType<Detekt>().matching { it.name in typeAwareDetektTasks }.configureEach {
        buildUponDefaultConfig.set(false)
        config.setFrom(rootProject.file("config/detekt/android-practices.yml"))
        exclude { it.file.path.contains(generatedSources) }
    }
    tasks.named("detekt").configure {
        val isAndroid = pluginManager.hasPlugin("com.android.base")
        dependsOn(if (isAndroid) "detektDebug" else "detektMain")
    }
}
