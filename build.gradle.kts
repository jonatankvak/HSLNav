// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.apollo) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
}

tasks.register("ktlintCheck") {
    group = "verification"
    description = "Runs ktlint checks on build-logic Kotlin sources."
    dependsOn(gradle.includedBuild("build-logic").task(":convention:ktlintCheck"))
}

tasks.register("ktlintFormat") {
    group = "formatting"
    description = "Formats build-logic Kotlin sources with ktlint."
    dependsOn(gradle.includedBuild("build-logic").task(":convention:ktlintFormat"))
}

tasks.register("detekt") {
    group = "verification"
    description = "Runs detekt on build-logic Kotlin sources."
    dependsOn(gradle.includedBuild("build-logic").task(":convention:detekt"))
}

tasks.register("detektBaseline") {
    group = "verification"
    description = "Generates detekt baseline for build-logic Kotlin sources."
    dependsOn(gradle.includedBuild("build-logic").task(":convention:detektBaseline"))
}

val allowedProjectDependencies = mapOf(
    ":app" to setOf(":feature:explore", ":core:designsystem", ":core:data", ":core:network", ":core:database", ":core:maps"),
    ":feature:explore" to setOf(":core:model", ":core:data", ":core:designsystem", ":core:maps"),
    ":core:data" to setOf(":core:model", ":core:network", ":core:database"),
    ":core:database" to emptySet(),
    ":core:network" to emptySet(),
    ":core:designsystem" to emptySet(),
    ":core:maps" to setOf(":core:model", ":core:designsystem"),
    ":core:model" to emptySet(),
)

tasks.register("verifyModuleBoundaries") {
    group = "verification"
    description = "Fails when a module adds a project dependency outside the approved graph."

    doLast {
        val declaredDependencyConfigurations = setOf(
            "api",
            "implementation",
            "testImplementation",
            "androidTestImplementation",
            "debugImplementation",
        )
        allowedProjectDependencies.forEach { (sourcePath, allowedTargets) ->
            val actualTargets = project(sourcePath).configurations
                .filter { it.name in declaredDependencyConfigurations }
                .flatMap { configuration ->
                    configuration.dependencies
                        .withType(org.gradle.api.artifacts.ProjectDependency::class.java)
                        .map { dependency -> dependency.path }
                }
                .toSet()
            val violations = actualTargets - allowedTargets
            check(violations.isEmpty()) {
                "$sourcePath has forbidden project dependencies: ${violations.sorted().joinToString()}"
            }
        }

        subprojects
            .filter { it.path.startsWith(":feature:") }
            .forEach { featureProject ->
                val featureTargets = featureProject.configurations
                    .filter { it.name in declaredDependencyConfigurations }
                    .flatMap { configuration ->
                        configuration.dependencies
                            .withType(org.gradle.api.artifacts.ProjectDependency::class.java)
                            .map { dependency -> dependency.path }
                    }
                    .filter { targetPath -> targetPath.startsWith(":feature:") }
                    .toSet()
                check(featureTargets.isEmpty()) {
                    "${featureProject.path} must not depend on another feature module: " +
                        featureTargets.sorted().joinToString()
                }
            }

        val classpathChecks = subprojects
            .filter { it.path.startsWith(":feature:") }
            .associate { it.path to "debugCompileClasspath" } +
            mapOf(":core:data" to "debugCompileClasspath")

        classpathChecks.forEach { (projectPath, configurationName) ->
            val isFeature = projectPath.startsWith(":feature:")
            val componentNames = project(projectPath).configurations
                .getByName(configurationName)
                .incoming.resolutionResult.allComponents
                .map { it.id.displayName }
            val forbidden = componentNames.filter { componentName ->
                (componentName.contains("project :core:network") && isFeature) ||
                    (componentName.contains("project :core:database") && isFeature) ||
                    componentName.contains("com.apollographql.apollo") ||
                    componentName.contains("com.apollographql.cache") ||
                    componentName.contains("androidx.room")
            }
            check(forbidden.isEmpty()) {
                "$projectPath leaks network or database implementation details onto its compile classpath: " +
                    forbidden.sorted().joinToString()
            }
        }
    }
}
