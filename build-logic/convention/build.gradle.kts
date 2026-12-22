import java.io.File

plugins {
    `kotlin-dsl`
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

group = "com.proj.hslnav.buildlogic"

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    implementation(libs.ktlint.gradlePlugin)
    implementation(libs.detekt.gradlePlugin)
    detektPlugins(libs.compose.rules.detekt)
}

ktlint {
    filter {
        exclude { it.file.path.contains("${File.separator}build${File.separator}") }
    }
}

tasks
    .matching { it.name.contains("KotlinScript") }
    .configureEach { enabled = false }

detekt {
    buildUponDefaultConfig.set(true)
    allRules.set(false)
    config.setFrom(rootProject.file("../config/detekt/detekt.yml"))
    baseline.set(layout.projectDirectory.file("detekt-baseline.xml").asFile)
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
        register("androidFeature") {
            id = "hslnav.android.feature"
            implementationClass = "HslAndroidFeatureConventionPlugin"
        }
        register("kotlinLibrary") {
            id = "hslnav.kotlin.library"
            implementationClass = "HslKotlinLibraryConventionPlugin"
        }
        register("hilt") {
            id = "hslnav.hilt"
            implementationClass = "HslHiltConventionPlugin"
        }
        register("codeQuality") {
            id = "hslnav.code.quality"
            implementationClass = "HslCodeQualityConventionPlugin"
        }
    }
}
