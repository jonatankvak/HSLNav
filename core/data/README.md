# Core data

Owns repository contracts and implementations, domain mapping, bundled static classpath assets (`Bundled*AssetSource`), and pure domain progression derivation.

## Package layout

- `nearby/`: Nearby transit repository coordinating `NearbyTransitRemoteSource`, `NearbyTransitApiCache` (spatial bucketing, TTL/LRU), `BundledNearbyTransitAssetSource`, and failure mapping.
- `catalog/`: Mode stop catalog repository coordinating `ModeCatalogRemoteSource`, `ModeCatalogApiCache`, and `BundledModeCatalogAssetSource`.
- `journey/`: Accepted journey repository backed by `JourneyDurableStore`.
- `territory/`: Territory repository, bundled GeoJSON asset source (`BundledTerritoryAssetSource`), GeoJSON parser, and polygon matcher.
- `progression/`: Pure derived `ProgressionEngine` and reactive `ProgressionRepository`.
- `di/`: Hilt bindings (`DataModule`).
