# Core network

Owns Apollo, Digitransit GraphQL operations, generated types, network DTOs, transport failures, and stateless **Remote Source** implementations (`*RemoteSource`). Apollo-generated types stay `internal` to this module, and all API caching lives in `:core:database` and `:core:data` (see `docs/adr/0003-caching-and-storage-architecture.md`).

## Package layout

- `nearby/`: Nearby transit remote source (`NearbyTransitRemoteSource`, `ApolloNearbyTransitRemoteSource`) and nearby-specific DTOs (`NetworkNearbyTransitData`).
- `catalog/`: Mode stop catalog remote source (`ModeStopCatalogRemoteSource`, `ApolloModeStopCatalogRemoteSource`) and catalog DTOs (`NetworkModeStopCatalog`).
- Root (`com.proj.hslnav.core.network`): Shared transport failures (`NetworkFailure`, `NetworkFailureMapping`) and shared location DTOs (`NetworkTransitLocation`).
- `di/`: Hilt bindings (`NetworkBindings`), `ApolloClient` provider (`NetworkModule`), and `@DigitransitApiKey`.
