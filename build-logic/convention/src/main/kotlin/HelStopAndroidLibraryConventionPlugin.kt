import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class HelStopAndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        pluginManager.apply("helstop.code.quality")
        extensions.configure<LibraryExtension> {
            compileSdk { version = release(37) }
            defaultConfig {
                minSdk = 30
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }
        val hasAndroidTests = layout.projectDirectory.dir("src/androidTest").asFile.exists()
        if (!hasAndroidTests) {
            extensions.configure<LibraryAndroidComponentsExtension> {
                beforeVariants { variantBuilder ->
                    variantBuilder.androidTest.enable = false
                }
            }
        }
    }
}
