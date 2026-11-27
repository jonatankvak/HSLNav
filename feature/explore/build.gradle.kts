plugins {
    id("hslnav.android.library")
    id("hslnav.android.compose")
}

android {
    namespace = "com.proj.hslnav.feature.explore"
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
}
