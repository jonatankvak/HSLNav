plugins {
    id("helstop.kotlin.library")
    id("helstop.hilt")
    alias(libs.plugins.apollo)
    alias(libs.plugins.kotlin.serialization)
}

apollo {
    service("digitransit") {
        srcDir("src/main/graphql/com/helstop/digitransit")
        packageName.set("com.helstop.core.network.digitransit.generated")
        schemaFiles.from(
            "src/main/graphql/com/helstop/digitransit/schema.graphqls",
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
