plugins {
    id("helstop.android.feature")
}

android {
    namespace = "com.helstop.feature.explore"
}

dependencies {
    implementation(project(":core:location"))
    implementation(project(":core:maps"))
}
