plugins {
    id("hslnav.kotlin.library")
    id("hslnav.hilt")
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
