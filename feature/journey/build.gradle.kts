plugins {
    id("hslnav.android.feature")
}

android {
    namespace = "com.proj.hslnav.feature.journey"
}

dependencies {
    implementation(project(":core:maps"))
}
