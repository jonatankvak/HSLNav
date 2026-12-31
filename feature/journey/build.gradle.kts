plugins {
    id("helstop.android.feature")
}

android {
    namespace = "com.helstop.feature.journey"
}

dependencies {
    implementation(project(":core:maps"))
}
