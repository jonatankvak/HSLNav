import dev.detekt.gradle.extensions.DetektExtension
import java.io.File
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.jlleitschuh.gradle.ktlint.KtlintExtension

class HslCodeQualityConventionPlugin : Plugin<Project> {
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
            baseline.set(layout.projectDirectory.file("detekt-baseline.xml").asFile)
        }

        dependencies {
            add("detektPlugins", libs.findLibrary("compose-rules-detekt").get())
        }
    }
}
