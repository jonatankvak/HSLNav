package com.proj.hslnav.core.database.internal

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

    private fun noOpMigration(startVersion: Int, endVersion: Int): Migration =
        object : Migration(startVersion, endVersion) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }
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
