import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class HelStopAndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        pluginManager.apply("helstop.code.quality")
        val appVersion = resolveAppVersion()
        extensions.configure<ApplicationExtension> {
            compileSdk { version = release(37) }
            defaultConfig {
                minSdk = 30
                targetSdk = 37
                versionCode = appVersion.code
                versionName = appVersion.name
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
            configureReleaseSigning(this)
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }
    }
}
