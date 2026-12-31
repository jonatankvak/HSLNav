plugins {
    id("helstop.kotlin.library")
    id("helstop.hilt")
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
