import java.io.File
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.process.CommandLineArgumentProvider

plugins {
    id("hslnav.android.library")
    id("hslnav.hilt")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

class RoomSchemaArgProvider(
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val schemaDir: File,
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("room.schemaLocation=${schemaDir.path}")
}

class RoomSchemaTestArgProvider(
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val schemaDir: File,
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("-Droom.schemaDir=${schemaDir.path}")
}

android {
    namespace = "com.proj.hslnav.core.database"

    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    testFixtures {
        enable = true
    }

    testOptions {
        // Lets JVM tests build a Room database and get framework exceptions such as
        // android.database.SQLException.
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            it.jvmArgumentProviders.add(RoomSchemaTestArgProvider(file("schemas")))
        }
    }
}

ksp {
    arg(RoomSchemaArgProvider(file("schemas")))
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.androidx.room.compiler)
    testFixturesApi(libs.junit)
    testFixturesImplementation(libs.androidx.room.runtime)
    // The -jvm artifact has SQLite for the computer that runs the tests. The one Gradle would pick for
    // an Android module only has it for phones. Room already brings the Android copy of sqlite-jvm.
    listOf(configurations.testFixturesImplementation, configurations.testImplementation).forEach {
        it(libs.androidx.sqlite.bundled.jvm) {
            exclude(group = "androidx.sqlite", module = "sqlite-jvm")
        }
    }
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
