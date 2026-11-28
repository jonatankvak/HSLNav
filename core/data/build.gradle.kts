plugins {
    id("hslnav.android.library")
    id("hslnav.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.proj.hslnav.core.data"
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
