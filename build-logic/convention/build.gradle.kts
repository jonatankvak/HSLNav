plugins {
    `kotlin-dsl`
}

group = "com.proj.hslnav.buildlogic"

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "hslnav.android.application"
            implementationClass = "HslAndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "hslnav.android.library"
            implementationClass = "HslAndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "hslnav.android.compose"
            implementationClass = "HslAndroidComposeConventionPlugin"
        }
        register("kotlinLibrary") {
            id = "hslnav.kotlin.library"
            implementationClass = "HslKotlinLibraryConventionPlugin"
        }
        register("hilt") {
            id = "hslnav.hilt"
            implementationClass = "HslHiltConventionPlugin"
        }
    }
}
