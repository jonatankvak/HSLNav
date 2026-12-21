# Core network

Owns Apollo, Digitransit GraphQL operations, normalized-cache configuration, generated types, network DTOs, transport failures, and **Remote Source** implementations (`*RemoteSource`). Apollo-generated types stay `internal` to this module.

## Package layout

- `nearby/`: Nearby transit remote source (`NearbyTransitRemoteSource`, `ApolloNearbyTransitRemoteSource`) and nearby-specific DTOs (`NetworkNearbyTransitData`).
- `catalog/`: Mode stop catalog remote source (`ModeCatalogRemoteSource`, `ApolloModeCatalogRemoteSource`) and catalog DTOs (`NetworkModeCatalog`).
- Root (`com.proj.hslnav.core.network`): Shared transport failures (`NetworkFailure`, `NetworkFailureMapping`) and shared location DTOs (`NetworkTransitLocation`).
- `di/`: Hilt bindings (`NetworkBindings`), `ApolloClient` provider (`NetworkModule`), and `@DigitransitApiKey`.
