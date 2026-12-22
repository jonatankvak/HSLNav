plugins {
    id("hslnav.android.feature")
}

android {
    namespace = "com.proj.hslnav.feature.explore"
}

dependencies {
    implementation(project(":core:location"))
    implementation(project(":core:maps"))
}
