plugins {
    id("hslnav.kotlin.library")
    id("hslnav.hilt")
    alias(libs.plugins.apollo)
    alias(libs.plugins.kotlin.serialization)
}

apollo {
    service("digitransit") {
        srcDir("src/main/graphql/com/proj/hslnav/digitransit")
        packageName.set("com.proj.hslnav.core.network.digitransit.generated")
        schemaFiles.from(
            "src/main/graphql/com/proj/hslnav/digitransit/schema.graphqls",
        )
        generateKotlinModels.set(true)
        generateAsInternal.set(true)
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(libs.apollo.runtime)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.paho.mqtt.client)
    testImplementation(libs.junit)
    testImplementation(libs.apollo.testing.support)
    testImplementation(libs.kotlinx.coroutines.test)
}
