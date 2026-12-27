plugins {
    id("hslnav.android.library")
    id("hslnav.android.compose")
}

android {
    namespace = "com.proj.hslnav.core.maps"
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.maplibre.compose)
    runtimeOnly(libs.maplibre.compose.runtime.opengl)
    testImplementation(libs.junit)
}
