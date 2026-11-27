plugins {
    id("hslnav.kotlin.library")
    id("hslnav.hilt")
    alias(libs.plugins.apollo)
}

apollo {
    service("digitransit") {
        srcDir("src/main/graphql/com/proj/hslnav/digitransit")
        packageName.set("com.proj.hslnav.core.network.digitransit.generated")
        schemaFiles.from(
            "src/main/graphql/com/proj/hslnav/digitransit/schema.graphqls",
            "src/main/graphql/com/proj/hslnav/digitransit/extra.graphqls",
        )
        generateKotlinModels.set(true)
        generateAsInternal.set(true)
        plugin(libs.apollo.normalized.cache.compiler.get().toString())
        pluginArgument(
            "com.apollographql.cache.packageName",
            "com.proj.hslnav.core.network.digitransit",
        )
    }
}

dependencies {
    implementation(libs.apollo.runtime)
    implementation(libs.apollo.normalized.cache)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.apollo.testing.support)
    testImplementation(libs.kotlinx.coroutines.test)
}
