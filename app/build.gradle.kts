import java.io.StringReader
import java.util.Properties
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.testing.Test

plugins {
    id("helstop.android.application")
    id("helstop.android.compose")
    id("helstop.hilt")
    alias(libs.plugins.kotlin.serialization)
}

val localProperties = Properties().apply {
    val text = providers
        .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
        .asText
        .orNull
    if (text != null) {
        StringReader(text).use(::load)
    }
}

/** Read from the environment, or else from `local.properties`. Blank when neither has it. */
fun localSetting(name: String): String = providers.environmentVariable(name)
    .orNull
    ?.trim()
    ?.takeUnless(String::isBlank)
    ?: localProperties.getProperty(name, "").trim()

fun javaString(value: String): String = value
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\r", "\\r")
    .replace("\n", "\\n")
    .let { "\"$it\"" }

android {
    namespace = "com.helstop.app"

    defaultConfig {
        applicationId = "com.helstop.app"
        testInstrumentationRunner = "com.helstop.app.HelStopTestRunner"
        listOf(
            "DIGITRANSIT_API_KEY",
            // Without all three, the build sends no diagnostics and never asks for consent (ADR 0006).
            "POSTHOG_PROJECT_TOKEN",
            "PRIVACY_CONTROLLER_NAME",
            "PRIVACY_CONTACT_EMAIL",
        ).forEach { name -> buildConfigField("String", name, javaString(localSetting(name))) }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        buildConfig = true
    }
}

tasks.withType<Test>().configureEach {
    // DiagnosticEventsAreDocumentedTest reads docs/privacy/diagnostics.md.
    inputs.file(rootProject.layout.projectDirectory.file("docs/privacy/diagnostics.md"))
        .withPropertyName("diagnosticsRecordDoc")
        .withPathSensitivity(PathSensitivity.NONE)
}

dependencies {
    implementation(project(":feature:explore"))
    implementation(project(":feature:journey"))
    implementation(project(":feature:profile"))
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:location"))
    implementation(project(":core:maps"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    implementation(libs.posthog.android)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(project(":core:testing"))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.lifecycle.viewmodel.compose)
    androidTestImplementation(libs.androidx.hilt.navigation.compose)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(project(":core:testing"))
    androidTestImplementation(libs.apollo.runtime)
    kspAndroidTest(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
