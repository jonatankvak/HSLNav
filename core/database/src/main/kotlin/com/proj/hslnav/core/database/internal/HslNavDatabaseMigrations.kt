package com.proj.hslnav.core.database.internal

import androidx.room.RoomDatabase
import androidx.room.migration.Migration

internal object HslNavDatabaseMigrations {
    /**
     * Explicit Room migrations applied across all build types.
     *
     * Durable Store tables (`journeys`, `journey_*`, `ongoing_journey*`) must preserve accepted and
     * ongoing user journeys across version upgrades. Disposable API Cache tables
     * (`mode_stop_catalog_locations`, `nearby_transit_cache_buckets`,
     * `nearby_transit_cache_items`) may be dropped and recreated during a migration when their
     * schema changes.
     */
    val ALL: Array<Migration> = arrayOf(Migration3To4, Migration4To5)
}

internal interface DatabaseBuilderPolicyTarget {
    fun addMigrations(vararg migrations: Migration)

    fun enableDestructiveMigration()
}

internal fun configureMigrationPolicy(
    target: DatabaseBuilderPolicyTarget,
    allowDestructiveMigration: Boolean,
    migrations: Array<Migration> = HslNavDatabaseMigrations.ALL,
) {
    if (migrations.isNotEmpty()) {
        target.addMigrations(*migrations)
    }
    if (allowDestructiveMigration) {
        target.enableDestructiveMigration()
    }
}

internal fun <T : RoomDatabase> RoomDatabase.Builder<T>.applyHslNavMigrationPolicy(
    allowDestructiveMigration: Boolean,
    migrations: Array<Migration> = HslNavDatabaseMigrations.ALL,
): RoomDatabase.Builder<T> {
    configureMigrationPolicy(
        target = object : DatabaseBuilderPolicyTarget {
            override fun addMigrations(vararg migrations: Migration) {
                this@applyHslNavMigrationPolicy.addMigrations(*migrations)
            }

            override fun enableDestructiveMigration() {
                this@applyHslNavMigrationPolicy.fallbackToDestructiveMigration(dropAllTables = true)
            }
        },
        allowDestructiveMigration = allowDestructiveMigration,
        migrations = migrations,
    )
    return this
}
