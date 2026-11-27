plugins {
    id("hslnav.android.library")
    id("hslnav.android.compose")
}

android {
    namespace = "com.proj.hslnav.core.designsystem"
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
}
