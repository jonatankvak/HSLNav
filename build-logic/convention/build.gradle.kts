import java.io.File

plugins {
    `kotlin-dsl`
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

group = "com.helstop.buildlogic"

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
            id = "helstop.android.application"
            implementationClass = "HelStopAndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "helstop.android.library"
            implementationClass = "HelStopAndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "helstop.android.compose"
            implementationClass = "HelStopAndroidComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "helstop.android.feature"
            implementationClass = "HelStopAndroidFeatureConventionPlugin"
        }
        register("kotlinLibrary") {
            id = "helstop.kotlin.library"
            implementationClass = "HelStopKotlinLibraryConventionPlugin"
        }
        register("hilt") {
            id = "helstop.hilt"
            implementationClass = "HelStopHiltConventionPlugin"
        }
        register("codeQuality") {
            id = "helstop.code.quality"
            implementationClass = "HelStopCodeQualityConventionPlugin"
        }
    }
}
