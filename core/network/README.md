# Core network

Owns Apollo, Digitransit GraphQL operations, HSL's live vehicle feed, generated types, transport failures, and stateless **Remote Source** implementations (`*RemoteSource`). They validate responses and return `:core:model` types. `Network*` types exist only for what is specific to the transport. Apollo-generated and MQTT client types stay `internal` to this module, and all API caching lives in `:core:database` and `:core:data` (see `docs/adr/0003-caching-and-storage-architecture.md`).

## Package layout

- `nearby/`: Nearby transit remote source (`NearbyTransitRemoteSource`, `ApolloNearbyTransitRemoteSource`) and its result before **Station Grouping**, with cacheability (`NetworkNearbyTransitData`).
- `catalog/`: Mode stop catalog remote source (`ModeStopCatalogRemoteSource`, `ApolloModeStopCatalogRemoteSource`) and its result before **Station Grouping** (`NetworkModeStopCatalog`).
- `vehicles/`: Live vehicle feed (`LiveVehicleRemoteSource`, `MqttLiveVehicleRemoteSource`) and the lookup of the trip a vehicle is running (`VehicleTripRemoteSource`, `ApolloVehicleTripRemoteSource`).
- Root (`com.proj.hslnav.core.network`): Shared transport failures (`NetworkFailure`, `NetworkFailureMapping`) and shared response checks and mapping (`PayloadValidation`, `TransitModeMapping`).
- `di/`: Hilt bindings (`NetworkBindings`), `ApolloClient` and live vehicle feed providers (`NetworkModule`), and `@DigitransitApiKey`.

## Live vehicle feed

HSL's [high-frequency positioning feed](https://digitransit.fi/en/developers/apis/5-realtime-api/vehicle-positions/high-frequency-positioning/) is MQTT over TLS at `mqtt.hsl.fi:8883`. Checked on 2026-12-23:

- **Access**: no login or API key. The trip lookup uses the routing API, which does need the Digitransit key.
- **Licence**: CC BY 4.0 under the [Digitransit terms](https://digitransit.fi/en/developers/apis/7-terms-of-use/), with credit and the date and time of receipt (`JON-60`).
- **Limits**: none are published for this feed, and Digitransit may limit heavy users. Keep to a small area, one connection per use, and slow reconnects.
- **Messages**: many are sent more than once. Only position messages (`vp`) are used, because Metro and ferries send no arrival or door events.
- **Metro**: positions are marked as set manually (`MAN`), not estimated (`DR`), also above ground.
- **Data use**: the four map cells around Rautatientori sent about 100 MB an hour at 22:30. Daytime was not measured.
- **Route IDs**: some have an extra variant, such as `1001H6` for route `1001H`, or `100HA3` for tram `100H`. The parser removes it, because the routing API does not know those IDs.
- **Trips**: of 477 vehicles, 474 have a route the routing API knows once the variant is removed. The others were `3002X3` trains and tram `1009TX`.
