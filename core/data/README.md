# Core data

Owns repository contracts and implementations, domain mapping, bundled static classpath assets (`Bundled*AssetSource`), and pure domain progression derivation.

## Package layout

- `nearby/`: Nearby transit repository coordinating `NearbyTransitRemoteSource`, `NearbyTransitApiCache` (spatial bucketing, TTL/LRU), `BundledNearbyTransitAssetSource`, and failure mapping.
- `catalog/`: Mode stop catalog repository coordinating `ModeStopCatalogRemoteSource`, `ModeStopCatalogApiCache`, and `BundledModeStopCatalogAssetSource`.
- `journey/`: Pure durable accepted-journey repository backed by `JourneyDurableStore`.
- `simulated/`: Curated Simulated Journeys (`BundledSimulatedJourneyAssetSource`), built from HSL's published GTFS feed.
- `territory/`: Territory repository, bundled GeoJSON asset source (`BundledTerritoryAssetSource`), GeoJSON parser, and polygon matcher.
- `progression/`: Pure derived `ProgressionEngine` and read-only `ProgressionRepository` (including idempotent journey reward summarization).
- `di/`: Hilt bindings (`DataModule`).
