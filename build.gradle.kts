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

val localVerificationTaskNames = setOf(
    "ktlintCheck",
    "detekt",
    "test",
    "lint",
    "assembleDebug",
)

tasks.register("verifyLocal") {
    group = "verification"
    description = "Runs the full local verification suite matching CI (boundaries, ktlint, detekt, tests, lint, debug + unsigned release APKs)."
    dependsOn("verifyModuleBoundaries", "ktlintCheck", "detekt", ":app:assembleRelease")
    dependsOn(
        subprojects.map { subproject ->
            subproject.tasks.matching { task -> task.name in localVerificationTaskNames }
        },
    )
}

val allowedProjectDependencies = mapOf(
    ":app" to setOf(
        ":feature:explore",
        ":feature:journey",
        ":feature:profile",
        ":core:common",
        ":core:model",
        ":core:designsystem",
        ":core:data",
        ":core:network",
        ":core:database",
        ":core:location",
        ":core:maps",
    ),
    ":feature:explore" to setOf(
        ":core:common",
        ":core:model",
        ":core:data",
        ":core:designsystem",
        ":core:location",
        ":core:maps",
    ),
    ":feature:journey" to setOf(":core:common", ":core:model", ":core:data", ":core:designsystem", ":core:maps"),
    ":feature:profile" to setOf(":core:common", ":core:model", ":core:data", ":core:designsystem"),
    ":core:common" to emptySet(),
    ":core:data" to setOf(":core:common", ":core:model", ":core:network", ":core:database", ":core:location"),
    ":core:database" to setOf(":core:model"),
    ":core:network" to setOf(":core:common"),
    ":core:designsystem" to emptySet(),
    ":core:location" to setOf(":core:common", ":core:model"),
    ":core:maps" to setOf(":core:model", ":core:designsystem"),
    ":core:model" to emptySet(),
    ":core:testing" to setOf(":core:common", ":core:model", ":core:data", ":core:location"),
)

val allowedTestOnlyProjectDependencies = mapOf(
    ":app" to setOf(":core:testing"),
    ":core:data" to setOf(":core:testing"),
)

tasks.register("verifyModuleBoundaries") {
    group = "verification"
    description = "Fails when a module adds a project dependency outside the approved graph."

    doLast {
        val dependencySuffixes = listOf("api", "implementation", "compileOnly", "runtimeOnly")

        fun String.isDependencyDeclarationConfiguration(): Boolean =
            dependencySuffixes.any { suffix ->
                equals(suffix, ignoreCase = false) ||
                    endsWith(suffix.replaceFirstChar(Char::uppercaseChar))
            }

        fun String.isTestDependencyConfiguration(): Boolean =
            isDependencyDeclarationConfiguration() &&
                (startsWith("test") || startsWith("androidTest"))

        fun String.isProductionDependencyConfiguration(): Boolean =
            isDependencyDeclarationConfiguration() &&
                !startsWith("test") &&
                !startsWith("androidTest")

        fun org.gradle.api.Project.projectDependencyPaths(predicate: (String) -> Boolean): Set<String> =
            configurations
                .filter { predicate(it.name) }
                .flatMap { configuration ->
                    configuration.dependencies
                        .withType(org.gradle.api.artifacts.ProjectDependency::class.java)
                        .map { dependency -> dependency.path }
                }
                .toSet()

        fun org.gradle.api.artifacts.Configuration.resolvedProjectPaths(): Set<String> =
            incoming.resolutionResult.allComponents
                .mapNotNull {
                    (it.id as? org.gradle.api.artifacts.component.ProjectComponentIdentifier)?.projectPath
                }
                .toSet()

        fun org.gradle.api.artifacts.Configuration.resolvedModuleGroups(): Set<String> =
            incoming.resolutionResult.allComponents
                .mapNotNull {
                    (it.id as? org.gradle.api.artifacts.component.ModuleComponentIdentifier)?.group
                }
                .toSet()

        val leafSubprojects = subprojects.filter { it.subprojects.isEmpty() }
        val unregisteredSubprojects = leafSubprojects.map { it.path }.toSet() - allowedProjectDependencies.keys
        check(unregisteredSubprojects.isEmpty()) {
            "Subprojects missing from allowedProjectDependencies: " +
                unregisteredSubprojects.sorted().joinToString()
        }

        allowedProjectDependencies.forEach { (sourcePath, allowedProductionTargets) ->
            val sourceProject = project(sourcePath)
            val actualProductionTargets =
                sourceProject.projectDependencyPaths(String::isProductionDependencyConfiguration)
            val productionViolations = actualProductionTargets - allowedProductionTargets
            check(productionViolations.isEmpty()) {
                "$sourcePath has forbidden production project dependencies: " +
                    productionViolations.sorted().joinToString()
            }

            val allowedTestTargets = allowedProductionTargets +
                allowedTestOnlyProjectDependencies[sourcePath].orEmpty() +
                if (sourcePath.startsWith(":feature:")) setOf(":core:testing") else emptySet()
            val actualTestTargets =
                sourceProject.projectDependencyPaths(String::isTestDependencyConfiguration)
            val testViolations = actualTestTargets - allowedTestTargets
            check(testViolations.isEmpty()) {
                "$sourcePath has forbidden test project dependencies: " +
                    testViolations.sorted().joinToString()
            }
        }

        subprojects
            .filter { it.path != ":core:testing" }
            .forEach { subproject ->
                val leakedTestingDeps = subproject
                    .projectDependencyPaths(String::isProductionDependencyConfiguration)
                    .filter { it == ":core:testing" }
                check(leakedTestingDeps.isEmpty()) {
                    "${subproject.path} must only depend on :core:testing in test configurations."
                }
            }

        subprojects
            .filter { it.path.startsWith(":feature:") }
            .forEach { featureProject ->
                val featureTargets = featureProject
                    .projectDependencyPaths(String::isDependencyDeclarationConfiguration)
                    .filter { targetPath -> targetPath.startsWith(":feature:") }
                    .toSet()
                check(featureTargets.isEmpty()) {
                    "${featureProject.path} must not depend on another feature module: " +
                        featureTargets.sorted().joinToString()
                }
            }

        val compileClasspathNames = setOf("debugCompileClasspath", "releaseCompileClasspath")
        val encapsulationProjects = subprojects
            .filter { it.path.startsWith(":feature:") } +
            project(":core:data")

        encapsulationProjects.forEach { targetProject ->
            val isFeature = targetProject.path.startsWith(":feature:")
            targetProject.configurations
                .filter { it.name in compileClasspathNames && it.isCanBeResolved }
                .forEach { compileClasspath ->
                    val resolvedProjects = compileClasspath.resolvedProjectPaths()
                    val forbiddenProjects = buildList {
                        if (isFeature && ":core:network" in resolvedProjects) add(":core:network")
                        if (isFeature && ":core:database" in resolvedProjects) add(":core:database")
                        if (":core:testing" in resolvedProjects) add(":core:testing")
                    }
                    check(forbiddenProjects.isEmpty()) {
                        "${targetProject.path} leaks forbidden implementation projects onto ${compileClasspath.name}: " +
                            forbiddenProjects.joinToString()
                    }
                }
        }

        val singleOwnerGroups = mapOf(
            "com.apollographql.apollo" to ":core:network",
            "com.apollographql.cache" to ":core:network",
            "androidx.room" to ":core:database",
            "org.maplibre" to ":core:maps",
            "com.google.android.gms" to ":core:location",
            "org.eclipse.paho" to ":core:network",
            "com.posthog" to ":app",
        )
        fun String.matchesOwnedGroup(ownedGroup: String): Boolean =
            this == ownedGroup || startsWith("$ownedGroup.")

        subprojects.forEach { subproject ->
            val forbiddenHere = singleOwnerGroups.filterValues { it != subproject.path }

            // Check resolved production compile classpaths (catches direct implementation/api/compileOnly
            // and any transitive api leaks across :app, :feature:*, and :core:*).
            subproject.configurations
                .filter { it.name in compileClasspathNames + "compileClasspath" && it.isCanBeResolved }
                .forEach { compileClasspath ->
                    val exposed = compileClasspath.resolvedModuleGroups()
                        .mapNotNull { resolvedGroup ->
                            forbiddenHere.entries
                                .firstOrNull { (ownedGroup, _) -> resolvedGroup.matchesOwnedGroup(ownedGroup) }
                                ?.let { (_, owner) -> resolvedGroup to owner }
                        }
                        .sortedBy { it.first }
                    check(exposed.isEmpty()) {
                        "${subproject.path} exposes ${exposed.joinToString { it.first }} on ${compileClasspath.name}; " +
                            "only ${exposed.map { it.second }.distinct().joinToString()} may use it."
                    }
                }

            // Also check direct production dependency declarations (including runtimeOnly) while
            // leaving test/androidTest configurations exempt.
            subproject.configurations
                .filter { it.name.isProductionDependencyConfiguration() }
                .forEach { config ->
                    val directViolations = config.dependencies
                        .withType(org.gradle.api.artifacts.ExternalModuleDependency::class.java)
                        .mapNotNull { dependency ->
                            val group = dependency.group ?: return@mapNotNull null
                            forbiddenHere.entries
                                .firstOrNull { (ownedGroup, _) -> group.matchesOwnedGroup(ownedGroup) }
                                ?.let { (_, owner) -> group to owner }
                        }
                        .distinct()
                        .sortedBy { it.first }
                    check(directViolations.isEmpty()) {
                        "${subproject.path} declares ${directViolations.joinToString { it.first }} in ${config.name}; " +
                            "only ${directViolations.map { it.second }.distinct().joinToString()} may use it."
                    }
                }
        }

        val productionClasspathNames = setOf(
            "debugCompileClasspath",
            "debugRuntimeClasspath",
            "releaseCompileClasspath",
            "releaseRuntimeClasspath",
            "compileClasspath",
            "runtimeClasspath",
        )
        subprojects
            .filter { it.path != ":core:testing" }
            .forEach { subproject ->
                subproject.configurations
                    .filter { it.name in productionClasspathNames && it.isCanBeResolved }
                    .forEach { classpath ->
                        check(":core:testing" !in classpath.resolvedProjectPaths()) {
                            "${subproject.path} leaks :core:testing onto ${classpath.name}."
                        }
                    }
            }
    }
}
