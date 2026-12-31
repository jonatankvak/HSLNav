import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.testing.Test

plugins {
    id("hslnav.android.library")
    id("hslnav.android.compose")
}

android {
    namespace = "com.proj.hslnav.core.designsystem"
}

tasks.withType<Test>().configureEach {
    // DesignTokenGuardrailTest scans production Kotlin sources across all modules.
    inputs.files(
        rootProject.fileTree(rootProject.layout.projectDirectory) {
            include("app/src/main/**/*.kt", "feature/*/src/main/**/*.kt", "core/*/src/main/**/*.kt")
        },
    ).withPropertyName("guardrailProductionSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    implementation(project(":core:model"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    debugImplementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
