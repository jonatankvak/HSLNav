# Core database

Owns Room/SQLite entities, DAOs, database setup, and persistence boundaries separated by storage durability. Room entities and DAOs stay `internal` and never leak outside `:core:database`.

The stores and caches take and return `:core:model` types. How those values become rows, CSV columns, and JSON is decided only here, next to the entities. Saved **Journeys** must stay readable after an update, so the `rowsKeepTheFormatOfEarlierVersions` tests pin that format.

## Package layout

- `journey/`: **Durable Store** for permanent user-owned accepted journeys with their **Rides** (`JourneyDurableStore`, `RoomJourneyDurableStore`, internal entities, `JourneyRows` mapping, and `JourneyDao`). Never expires.
- `ongoing/`: **Durable Store** for the one **Ongoing Journey** (`OngoingJourneyStore`, `RoomOngoingJourneyStore`, `SavedOngoingJourney`, internal entities, `OngoingJourneyRows` and `OngoingJourneyAnswerRows` mapping, `OngoingJourneyJson`, and DAOs): player locations, vehicle positions, **Vehicle Trips**, offline periods, answers, and the outcome. It stays on the phone. Vehicle data is deleted once the journey is accepted, and the rest once the player has seen the result.
- `cache/`: Disposable **API Cache** tables safe to clear without losing user progression (`ModeStopCatalogApiCache`, `RoomModeStopCatalogApiCache`, `NearbyTransitApiCache`, `RoomNearbyTransitApiCache`, `CachedNearbyTransitBucket`, internal cache entities and DAOs).
- `internal/`: Internal `HelStopRoomDatabase` (`helstop.db`), explicit migration registry (`HelStopDatabaseMigrations`), and shared column encoding of modes and kinds (`TransitColumns`).
- `di/`: Hilt bindings (`DatabaseModule` for the stores, `DaoModule` for their DAOs) and `@DatabaseAllowDestructiveMigration` qualifier, alongside the public `HelStopDatabaseProvider` lifecycle holder.

## Tests

JVM tests (`src/test`, part of `verifyLocal`) use every store and cache through its own interface on the real Room database, so queries, cascades, and transactions run for real and there are no fake DAOs. Add tests of store behavior there.

`InMemoryDatabaseRule` in `src/testFixtures` opens that database in memory with `BundledSQLiteDriver`. It gives each store and cache by its public interface, and can make inserts, updates, or deletes fail. `:core:data` uses it too, with `testImplementation(testFixtures(project(":core:database")))`, so do not write an in-memory copy of a store there. The one copy left is `InMemoryOngoingJourneyStore`, which the virtual-time **Ongoing Journey** tests use. Room stays an `implementation` detail of the fixtures, and `verifyModuleBoundaries` rejects them in production configurations.

The app itself uses the SQLite of the phone. `HelStopDatabaseMigrationTest` in `src/androidTest` checks that one: the migrations between schema versions, and that the **Journey**, **Ongoing Journey**, and nearby transit stores work after them.

## Schema export

`HelStopRoomDatabase` enables `exportSchema = true`, and KSP writes versioned Room schema snapshots to:

```text
core/database/schemas/com.helstop.core.database.internal.HelStopRoomDatabase/<version>.json
```

Commit every exported `<version>.json` file alongside the schema change that produced it. The `schemas/` directory is also wired into `androidTest` assets so instrumented Room migration tests can load historical schema snapshots directly.

## Migration policy (ADR-0003)

`HelStopDatabaseProvider` applies `HelStopDatabaseMigrations.ALL` across all build types and gates destructive fallback via `@DatabaseAllowDestructiveMigration` (bound to `BuildConfig.DEBUG` in `:app`'s `AppModule`):

- **Debug builds** (`allowDestructiveMigration = true`): register all explicit migrations and keep `fallbackToDestructiveMigration(dropAllTables = true)` for fast local iteration.
- **Release builds** (`allowDestructiveMigration = false`): register all explicit migrations and **never** enable destructive fallback, preventing silent loss of accepted **Journeys** when a schema bump ships.

### Changing the schema

Whenever any Room entity changes after the baseline exported schema (`version = 3`):

1. Increment `HelStopRoomDatabase.VERSION`.
2. Add an explicit `Migration(oldVersion, newVersion)` to `HelStopDatabaseMigrations.ALL`:
   - **Durable Store tables** (`journeys`, `journey_*`, `ongoing_journey*`): preserve existing rows with lossless `ALTER TABLE` / table-copy SQL so accepted **Journeys** and **Discoveries** are never lost.
   - **Disposable API Cache tables** (`mode_stop_catalog_locations`, `nearby_transit_cache_buckets`, `nearby_transit_cache_items`): may be dropped and recreated cleanly inside the migration when their columns or indexes change; repositories repopulate them from the **Remote Source** or **Bundled Fallback** on next read.
3. Compile `:core:database` so KSP exports the new `<newVersion>.json` snapshot under `core/database/schemas/` and commit it.
4. Update `HelStopRoomDatabaseSchemaTest` (and add migration verification tests for the new version step).
