import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction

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
)

tasks.register("verifyLocal") {
    group = "verification"
    description = "Runs the full local verification suite matching CI (boundaries, ktlint, detekt, tests, lint, debug + unsigned release APKs)."
    dependsOn(
        "verifyModuleBoundaries",
        "ktlintCheck",
        "detekt",
        ":app:assembleDebug",
        ":app:assembleRelease",
    )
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
    ":core:network" to setOf(":core:common", ":core:model"),
    ":core:designsystem" to setOf(":core:model"),
    ":core:location" to setOf(":core:common", ":core:model"),
    ":core:maps" to setOf(":core:model", ":core:designsystem"),
    ":core:model" to emptySet(),
    ":core:testing" to setOf(":core:common", ":core:model", ":core:data", ":core:location"),
)

val allowedTestOnlyProjectDependencies = mapOf(
    ":app" to setOf(":core:testing"),
    ":core:data" to setOf(":core:testing"),
)

val singleOwnerGroups = mapOf(
    "com.apollographql.apollo" to ":core:network",
    "com.apollographql.cache" to ":core:network",
    "androidx.room" to ":core:database",
    "androidx.sqlite" to ":core:database",
    "org.maplibre" to ":core:maps",
    "com.google.android.gms" to ":core:location",
    "org.eclipse.paho" to ":core:network",
    "com.posthog" to ":app",
)

abstract class VerifyRegisteredModulesTask : DefaultTask() {
    @get:Input
    abstract val leafSubprojectPaths: SetProperty<String>

    @get:Input
    abstract val allowedModulePaths: SetProperty<String>

    @TaskAction
    fun verify() {
        val unregisteredSubprojects = leafSubprojectPaths.get() - allowedModulePaths.get()
        check(unregisteredSubprojects.isEmpty()) {
            "Subprojects missing from allowedProjectDependencies: " +
                unregisteredSubprojects.sorted().joinToString()
        }
    }
}

abstract class VerifySubprojectBoundariesTask : DefaultTask() {
    @get:Input
    abstract val modulePath: Property<String>

    @get:Input
    abstract val registeredModule: Property<Boolean>

    @get:Input
    abstract val allowedProductionTargets: SetProperty<String>

    @get:Input
    abstract val allowedTestTargets: SetProperty<String>

    @get:Input
    abstract val singleOwnerLibraryGroups: MapProperty<String, String>

    @get:Input
    abstract val declaredProductionProjectDeps: SetProperty<String>

    @get:Input
    abstract val declaredTestProjectDeps: SetProperty<String>

    @get:Input
    abstract val declaredAllProjectDeps: SetProperty<String>

    @get:Input
    abstract val declaredProductionExternalGroups: MapProperty<String, Set<String>>

    @get:Input
    abstract val resolvedProjectPathsByClasspath: MapProperty<String, Set<String>>

    @get:Input
    abstract val resolvedTestFixturesByClasspath: MapProperty<String, Set<String>>

    @get:Input
    abstract val resolvedModuleGroupsByClasspath: MapProperty<String, Set<String>>

    @TaskAction
    fun verify() {
        val sourcePath = modulePath.get()
        val prodDeps = declaredProductionProjectDeps.get()

        if (registeredModule.get()) {
            val productionViolations = prodDeps - allowedProductionTargets.get()
            check(productionViolations.isEmpty()) {
                "$sourcePath has forbidden production project dependencies: " +
                    productionViolations.sorted().joinToString()
            }

            val testViolations = declaredTestProjectDeps.get() - allowedTestTargets.get()
            check(testViolations.isEmpty()) {
                "$sourcePath has forbidden test project dependencies: " +
                    testViolations.sorted().joinToString()
            }
        }

        if (sourcePath != ":core:testing") {
            check(":core:testing" !in prodDeps) {
                "$sourcePath must only depend on :core:testing in test configurations."
            }
        }

        val isFeature = sourcePath.startsWith(":feature:")
        if (isFeature) {
            val featureTargets = declaredAllProjectDeps.get().filter { it.startsWith(":feature:") }.toSet()
            check(featureTargets.isEmpty()) {
                "$sourcePath must not depend on another feature module: " +
                    featureTargets.sorted().joinToString()
            }
        }

        val compileClasspathNames = setOf("debugCompileClasspath", "releaseCompileClasspath")
        val resolvedProjects = resolvedProjectPathsByClasspath.get()
        val resolvedGroups = resolvedModuleGroupsByClasspath.get()

        if (registeredModule.get()) {
            check(resolvedProjects.isNotEmpty()) {
                "$sourcePath resolved no production classpaths; verifyModuleBoundaries cannot validate leaks."
            }
            check(resolvedGroups.isNotEmpty()) {
                "$sourcePath resolved no compile classpaths; verifyModuleBoundaries cannot validate single-owner groups."
            }
        }

        resolvedProjects.forEach { (configName, projectPaths) ->
            if ((isFeature || sourcePath == ":core:data") && configName in compileClasspathNames) {
                val forbiddenProjects = buildList {
                    if (isFeature && ":core:network" in projectPaths) add(":core:network")
                    if (isFeature && ":core:database" in projectPaths) add(":core:database")
                    if (":core:testing" in projectPaths) add(":core:testing")
                }
                check(forbiddenProjects.isEmpty()) {
                    "$sourcePath leaks forbidden implementation projects onto $configName: " +
                        forbiddenProjects.joinToString()
                }
            }
            if (sourcePath != ":core:testing") {
                check(":core:testing" !in projectPaths) {
                    "$sourcePath leaks :core:testing onto $configName."
                }
            }
        }

        resolvedTestFixturesByClasspath.get().forEach { (configName, projectPaths) ->
            check(projectPaths.isEmpty()) {
                "$sourcePath leaks the test fixtures of ${projectPaths.sorted().joinToString()} onto $configName."
            }
        }

        val forbiddenHere = singleOwnerLibraryGroups.get().filterValues { it != sourcePath }
        fun String.matchesOwnedGroup(ownedGroup: String): Boolean =
            this == ownedGroup || startsWith("$ownedGroup.")

        resolvedGroups.forEach { (configName, groups) ->
            val exposed = groups
                .mapNotNull { resolvedGroup ->
                    forbiddenHere.entries
                        .firstOrNull { (ownedGroup, _) -> resolvedGroup.matchesOwnedGroup(ownedGroup) }
                        ?.let { (_, owner) -> resolvedGroup to owner }
                }
                .sortedBy { it.first }
            check(exposed.isEmpty()) {
                "$sourcePath exposes ${exposed.joinToString { it.first }} on $configName; " +
                    "only ${exposed.map { it.second }.distinct().joinToString()} may use it."
            }
        }

        declaredProductionExternalGroups.get().forEach { (configName, groups) ->
            val directViolations = groups
                .mapNotNull { group ->
                    forbiddenHere.entries
                        .firstOrNull { (ownedGroup, _) -> group.matchesOwnedGroup(ownedGroup) }
                        ?.let { (_, owner) -> group to owner }
                }
                .distinct()
                .sortedBy { it.first }
            check(directViolations.isEmpty()) {
                "$sourcePath declares ${directViolations.joinToString { it.first }} in $configName; " +
                    "only ${directViolations.map { it.second }.distinct().joinToString()} may use it."
            }
        }
    }
}

private fun collectResolvedProjectPaths(root: ResolvedComponentResult): Set<String> {
    val visited = HashSet<ComponentIdentifier>()
    val projectPaths = HashSet<String>()
    val stack = ArrayDeque<ResolvedComponentResult>()
    stack.add(root)
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        if (!visited.add(current.id)) continue
        (current.id as? ProjectComponentIdentifier)?.let { projectPaths.add(it.projectPath) }
        current.dependencies.forEach { dep ->
            if (dep is ResolvedDependencyResult) stack.add(dep.selected)
        }
    }
    return projectPaths
}

/** The projects in [root]'s graph that contribute their test fixtures and not only their production code. */
private fun collectResolvedTestFixtures(root: ResolvedComponentResult): Set<String> {
    val visited = HashSet<ComponentIdentifier>()
    val projectPaths = HashSet<String>()
    val stack = ArrayDeque<ResolvedComponentResult>()
    stack.add(root)
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        if (!visited.add(current.id)) continue
        val hasTestFixtures = current.variants.any { variant ->
            variant.capabilities.any { it.name.endsWith("-test-fixtures") }
        }
        (current.id as? ProjectComponentIdentifier)?.takeIf { hasTestFixtures }?.let { projectPaths.add(it.projectPath) }
        current.dependencies.forEach { dep ->
            if (dep is ResolvedDependencyResult) stack.add(dep.selected)
        }
    }
    return projectPaths
}

private fun collectResolvedModuleGroups(root: ResolvedComponentResult): Set<String> {
    val visited = HashSet<ComponentIdentifier>()
    val moduleGroups = HashSet<String>()
    val stack = ArrayDeque<ResolvedComponentResult>()
    stack.add(root)
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        if (!visited.add(current.id)) continue
        (current.id as? ModuleComponentIdentifier)?.let { moduleGroups.add(it.group) }
        current.dependencies.forEach { dep ->
            if (dep is ResolvedDependencyResult) stack.add(dep.selected)
        }
    }
    return moduleGroups
}

val verifyModuleBoundariesTask = tasks.register<VerifyRegisteredModulesTask>("verifyModuleBoundaries") {
    group = "verification"
    description = "Fails when a module adds a project dependency outside the approved graph."
    leafSubprojectPaths.set(subprojects.filter { it.subprojects.isEmpty() }.map { it.path }.toSet())
    allowedModulePaths.set(allowedProjectDependencies.keys)
}

subprojects {
    val subprojectTask = tasks.register<VerifySubprojectBoundariesTask>("verifyModuleBoundaries") {
        group = "verification"
        description = "Verifies module dependency boundaries for ${project.path}."
        modulePath.set(project.path)
        singleOwnerLibraryGroups.set(singleOwnerGroups)

        val allowedProd = allowedProjectDependencies[project.path]
        registeredModule.set(allowedProd != null)
        allowedProductionTargets.set(allowedProd.orEmpty())
        val allowedTest = allowedProd.orEmpty() +
            allowedTestOnlyProjectDependencies[project.path].orEmpty() +
            if (project.path.startsWith(":feature:")) setOf(":core:testing") else emptySet()
        allowedTestTargets.set(allowedTest)
    }

    verifyModuleBoundariesTask.configure {
        dependsOn(subprojectTask)
    }

    val compileClasspathNames = setOf("debugCompileClasspath", "releaseCompileClasspath", "compileClasspath")
    val productionClasspathNames = setOf(
        "debugCompileClasspath",
        "debugRuntimeClasspath",
        "releaseCompileClasspath",
        "releaseRuntimeClasspath",
        "compileClasspath",
        "runtimeClasspath",
    )

    configurations.configureEach {
        val config = this
        if (config.name in productionClasspathNames) {
            subprojectTask.configure {
                if (config.isCanBeResolved) {
                    val rootComponent = config.incoming.resolutionResult.rootComponent
                    resolvedProjectPathsByClasspath.put(config.name, rootComponent.map(::collectResolvedProjectPaths))
                    resolvedTestFixturesByClasspath.put(config.name, rootComponent.map(::collectResolvedTestFixtures))
                    if (config.name in compileClasspathNames) {
                        resolvedModuleGroupsByClasspath.put(config.name, rootComponent.map(::collectResolvedModuleGroups))
                    }
                }
            }
        }
    }

    afterEvaluate {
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

        fun Project.projectDependencyPaths(predicate: (String) -> Boolean): Set<String> =
            configurations
                .filter { predicate(it.name) }
                .flatMap { configuration ->
                    configuration.dependencies
                        .withType(ProjectDependency::class.java)
                        .map { dependency -> dependency.path }
                }
                // The tests of a module with test fixtures depend on the module itself.
                .filter { it != path }
                .toSet()

        subprojectTask.configure {
            declaredProductionProjectDeps.set(project.projectDependencyPaths(String::isProductionDependencyConfiguration))
            declaredTestProjectDeps.set(project.projectDependencyPaths(String::isTestDependencyConfiguration))
            declaredAllProjectDeps.set(project.projectDependencyPaths(String::isDependencyDeclarationConfiguration))

            configurations
                .filter { it.name.isProductionDependencyConfiguration() }
                .forEach { config ->
                    val groups = config.dependencies
                        .withType(ExternalModuleDependency::class.java)
                        .mapNotNull { it.group }
                        .toSet()
                    if (groups.isNotEmpty()) {
                        declaredProductionExternalGroups.put(config.name, groups)
                    }
                }
        }
    }
}
