# Core database

Owns Room/SQLite entities, DAOs, database setup, and persistence boundaries separated by storage durability. Room entities and DAOs stay `internal` and never leak outside `:core:database`.

## Package layout

- `journey/`: **Durable Store** for permanent user-owned accepted journeys (`JourneyDurableStore`, `RoomJourneyDurableStore`, `StoredJourneyModels`, internal `JourneyEntities` and `JourneyDao`). Never expires.
- `cache/`: Disposable **API Cache** tables safe to clear without losing user progression (`ModeStopCatalogApiCache`, `RoomModeStopCatalogApiCache`, `CachedModeStopCatalogLocation`, `NearbyTransitApiCache`, `RoomNearbyTransitApiCache`, `CachedNearbyTransit*`, internal cache entities and DAOs).
- `internal/`: Internal `HslNavRoomDatabase` (`hslnav.db`) and shared encoding helpers (`ModesCsvCodec`).
- `di/`: Hilt bindings (`DatabaseModule`), alongside the public `HslNavDatabaseProvider` lifecycle holder.
