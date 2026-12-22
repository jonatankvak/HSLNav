package com.proj.hslnav.core.database.internal

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HslNavDatabaseMigrationPolicyTest {
    @Test
    fun debugPolicyEnablesDestructiveMigration() {
        val target = RecordingPolicyTarget()

        configureMigrationPolicy(
            target = target,
            allowDestructiveMigration = true,
            migrations = emptyArray(),
        )

        assertTrue(target.destructiveMigrationEnabled)
        assertTrue(target.registeredMigrations.isEmpty())
    }

    @Test
    fun releasePolicyOmitsDestructiveMigration() {
        val target = RecordingPolicyTarget()

        configureMigrationPolicy(
            target = target,
            allowDestructiveMigration = false,
            migrations = emptyArray(),
        )

        assertFalse(target.destructiveMigrationEnabled)
        assertTrue(target.registeredMigrations.isEmpty())
    }

    @Test
    fun releasePolicyRegistersExplicitMigrationsWithoutDestructiveFallback() {
        val target = RecordingPolicyTarget()
        val migration = noOpMigration(startVersion = 3, endVersion = 4)

        configureMigrationPolicy(
            target = target,
            allowDestructiveMigration = false,
            migrations = arrayOf(migration),
        )

        assertFalse(target.destructiveMigrationEnabled)
        assertEquals(listOf(migration), target.registeredMigrations)
    }

    @Test
    fun debugPolicyRegistersExplicitMigrationsAlongsideDestructiveFallback() {
        val target = RecordingPolicyTarget()
        val migration = noOpMigration(startVersion = 3, endVersion = 4)

        configureMigrationPolicy(
            target = target,
            allowDestructiveMigration = true,
            migrations = arrayOf(migration),
        )

        assertTrue(target.destructiveMigrationEnabled)
        assertEquals(listOf(migration), target.registeredMigrations)
    }

    @Test
    fun registeredMigrationsHaveValidForwardVersionRanges() {
        HslNavDatabaseMigrations.ALL.forEach { migration ->
            assertTrue(
                "Migration ${migration.startVersion}->${migration.endVersion} must upgrade forward",
                migration.endVersion > migration.startVersion,
            )
            assertTrue(
                "Migration endVersion ${migration.endVersion} exceeds DB version ${HslNavRoomDatabase.VERSION}",
                migration.endVersion <= HslNavRoomDatabase.VERSION,
            )
        }
    }

    @Test
    fun committedPriorSchemasHaveUniqueMigrationsReachingCurrentVersion() {
        val schemaDir = File(
            File(System.getProperty("room.schemaDir") ?: "schemas"),
            HslNavRoomDatabase::class.java.name,
        )
        assertTrue(
            "Expected exported schema directory at ${schemaDir.absolutePath}",
            schemaDir.isDirectory,
        )

        val exportedVersions = schemaDir.listFiles()
            .orEmpty()
            .mapNotNull { file -> SCHEMA_FILENAME_REGEX.matchEntire(file.name)?.groupValues?.get(1)?.toInt() }
            .toSet()

        assertTrue(
            "Expected current schema version ${HslNavRoomDatabase.VERSION}.json in ${schemaDir.absolutePath}",
            HslNavRoomDatabase.VERSION in exportedVersions,
        )

        val priorVersions = exportedVersions.filter { it < HslNavRoomDatabase.VERSION }.toSet()
        val edges = HslNavDatabaseMigrations.ALL.map { it.startVersion to it.endVersion }
        val result = validateMigrationCoverage(
            priorExportedVersions = priorVersions,
            targetVersion = HslNavRoomDatabase.VERSION,
            migrationEdges = edges,
        )

        assertEquals(
            "Duplicate (startVersion, endVersion) migrations registered: ${result.duplicateEdges}",
            emptySet<Pair<Int, Int>>(),
            result.duplicateEdges,
        )
        assertEquals(
            "Exported prior schema versions missing a migration path to v${HslNavRoomDatabase.VERSION}: " +
                "${result.unreachableVersions}",
            emptySet<Int>(),
            result.unreachableVersions,
        )
    }

    @Test
    fun migrationCoverageGuardPassesForValidChainAndShortcuts() {
        val chainResult = validateMigrationCoverage(
            priorExportedVersions = setOf(3, 4),
            targetVersion = 5,
            migrationEdges = listOf(3 to 4, 4 to 5),
        )
        assertEquals(emptySet<Pair<Int, Int>>(), chainResult.duplicateEdges)
        assertEquals(emptySet<Int>(), chainResult.unreachableVersions)

        val shortcutResult = validateMigrationCoverage(
            priorExportedVersions = setOf(3, 4),
            targetVersion = 5,
            migrationEdges = listOf(3 to 5, 4 to 5),
        )
        assertEquals(emptySet<Pair<Int, Int>>(), shortcutResult.duplicateEdges)
        assertEquals(emptySet<Int>(), shortcutResult.unreachableVersions)
    }

    @Test
    fun migrationCoverageGuardDetectsMissingLinks() {
        val result = validateMigrationCoverage(
            priorExportedVersions = setOf(3, 4),
            targetVersion = 5,
            migrationEdges = listOf(3 to 4),
        )

        assertEquals(emptySet<Pair<Int, Int>>(), result.duplicateEdges)
        assertEquals(setOf(3, 4), result.unreachableVersions)
    }

    @Test
    fun migrationCoverageGuardDetectsDuplicateMigrationPairs() {
        val result = validateMigrationCoverage(
            priorExportedVersions = setOf(3),
            targetVersion = 4,
            migrationEdges = listOf(3 to 4, 3 to 4),
        )

        assertEquals(setOf(3 to 4), result.duplicateEdges)
        assertEquals(emptySet<Int>(), result.unreachableVersions)
    }

    private fun noOpMigration(startVersion: Int, endVersion: Int): Migration =
        object : Migration(startVersion, endVersion) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

    private companion object {
        val SCHEMA_FILENAME_REGEX = Regex("""^(\d+)\.json$""")
    }
}

private data class MigrationCoverageResult(
    val duplicateEdges: Set<Pair<Int, Int>>,
    val unreachableVersions: Set<Int>,
)

private fun validateMigrationCoverage(
    priorExportedVersions: Set<Int>,
    targetVersion: Int,
    migrationEdges: List<Pair<Int, Int>>,
): MigrationCoverageResult {
    val seen = mutableSetOf<Pair<Int, Int>>()
    val duplicates = mutableSetOf<Pair<Int, Int>>()
    val adjacency = mutableMapOf<Int, MutableSet<Int>>()

    migrationEdges.forEach { edge ->
        if (!seen.add(edge)) {
            duplicates += edge
        }
        adjacency.getOrPut(edge.first) { mutableSetOf() }.add(edge.second)
    }

    val unreachable = priorExportedVersions.filterNot { startVersion ->
        canReachVersion(
            startVersion = startVersion,
            targetVersion = targetVersion,
            adjacency = adjacency,
        )
    }.toSet()

    return MigrationCoverageResult(
        duplicateEdges = duplicates,
        unreachableVersions = unreachable,
    )
}

private fun canReachVersion(
    startVersion: Int,
    targetVersion: Int,
    adjacency: Map<Int, Set<Int>>,
): Boolean {
    val visited = mutableSetOf(startVersion)
    val queue = ArrayDeque<Int>().apply { add(startVersion) }

    while (queue.isNotEmpty() && targetVersion !in visited) {
        val current = queue.removeFirst()
        adjacency[current].orEmpty()
            .filter(visited::add)
            .forEach(queue::addLast)
    }
    return targetVersion in visited
}

private class RecordingPolicyTarget : DatabaseBuilderPolicyTarget {
    val registeredMigrations = mutableListOf<Migration>()
    var destructiveMigrationEnabled: Boolean = false
        private set

    override fun addMigrations(vararg migrations: Migration) {
        registeredMigrations += migrations
    }

    override fun enableDestructiveMigration() {
        destructiveMigrationEnabled = true
    }
}
