# Core data

Owns repository contracts and implementations, bundled static classpath assets (`Bundled*AssetSource`, read once in the background by `BundledFile`), and pure domain progression derivation.

## Package layout

- `nearby/`: Nearby transit repository coordinating `NearbyTransitRemoteSource`, `NearbyTransitApiCache` (spatial bucketing, TTL/LRU), `BundledNearbyTransitAssetSource`, and failure mapping. Applies **Station Grouping** before caching, so every source returns **Transit Locations**.
- `catalog/`: **Mode Stop Catalogs**, internal to this module and used only by `progression/`. `ModeStopCatalogRepository` coordinates `ModeStopCatalogRemoteSource`, `ModeStopCatalogApiCache`, and `BundledModeStopCatalogAssetSource`, and refreshes stale catalogs by itself in the background when they are first observed.
- `vehicles/`: **Live Vehicles** near the player, followed anywhere, or one at a time, each with its **Vehicle Trip** (`LiveVehicleRepository`). Owns reconnecting, removing silent vehicles, and retrying trip lookups. Nothing is stored.
- `rides/`: Pure ride matching (`RideMatcher`). Compares a log of player locations and **Live Vehicles** with the rules in `docs/adr/0004-ride-based-journeys.md`, and returns matched rides, rejected travel with a reason, the vehicles to keep following, and what `ongoing/` needs for the path and the automatic end: when the player last travelled fast, and when they left the vehicle of a ride that goes on. Every limit is in `RideLimits` and stays provisional until it is checked on real **Rides**. Nothing is stored.
- `ongoing/`: The **Ongoing Journey**. `OngoingJourneyRepository` is the single interface used by features and `:app` runtime hosts. `run()` records locations and **Live Vehicles**, matches rides every five seconds, saves everything as it goes, and ends the journey about 15 minutes after the last **Ride**. `verify()` holds **Pending Rides** for up to 24 hours, asks about **Undecided Rides**, and saves the **Verified Rides** as a **Journey**. Internally, `DefaultOngoingJourneyRepository` only runs the location and vehicle streams and the waiting between steps. `OngoingJourneyJournal` owns everything else behind one lock, and matches a copy outside it, so that recording never waits. Its `JournalEntry` takes one journey from tracking to its end and keeps what was recorded and the state shown to the player together. `OngoingJourneyRecord` owns what was recorded, its copy in the **Durable Store**, and when **Live Vehicles** could not be seen. When saving fails, `run()` and `verify()` try again. `UndecidedRides` holds every rule about which question to ask and what an answer decides. The service in `:app` keeps `run()` going.
- `territory/`: Territory repository, which also decides what is inside the **HSL Service Area** (`HslServiceArea`), bundled GeoJSON asset source (`BundledTerritoryAssetSource`), GeoJSON parser, and polygon matcher.
- `progression/`: Accepted **Journeys** and the **Progression** derived from them. `ProgressionRepository` is the single interface features use to observe both, reveal one **Journey** with its rewards, and reset all progress. It reads `JourneyDurableStore` and derives everything with the pure `ProgressionEngine`. New **Journeys** are only saved by `ongoing/`.
- `attribution/`: Read-only `DataAttributionRepository` exposing latest API cache receive timestamps alongside the bundled HSL GTFS snapshot version.
- `di/`: Hilt bindings (`DataModule`).

## Bundled stop data

The stop data in `src/main/resources` comes from HSL's public GTFS feed, <https://infopalvelut.storage.hsldev.com/gtfs/hsl.zip>, `feed_version` `2026-12-22 05:11:28` (`Europe/Helsinki`), licensed under **CC BY 4.0** (`© HSL`; terms of use at <https://digitransit.fi/en/developers/apis/7-terms-of-use/>):

- `catalogs/offline_mode_catalogs.json`: the offline **Mode Stop Catalogs**. Metro and Ferry are complete. Commuter Rail (40 of 61) and Tram (31 of 363) are samples, so offline totals are lower than online ones. A tram stop usually has one ID per direction, and the sample keeps one of them.
- `nearby/helsinki_offline_stops.json`: a small central-Helsinki subset for Explore.

To refresh them, download the feed and update each entry from `stops.txt`:

1. Find the row whose `stop_id` is the entry's `id` without `HSL:`. If a stop has a `parent_station`, use that station's row and ID instead, because live data is grouped by station.
2. Copy `stop_name`, `stop_lat`, and `stop_lon`. `kind` is `STATION` when `location_type` is `1`, otherwise `STOP`.
3. Set `modes` in the nearby file from the routes that serve the stop, or any stop of the station (`stop_times.txt` → `trips.txt` → `routes.txt`). Route types: `0` and `900` Tram, `1` Metro, `4` Ferry, `109` Commuter Rail, `7xx` Bus.
4. Replace an entry that no route serves any more with the nearest stop of the same mode. Never make up an ID.
5. Add new Metro and Ferry stops to the catalogs.
6. Update the feed version above and `TransitDataFreshness.BUNDLED_HSL_GTFS_FEED_VERSION` in `:core:model`, then run `./gradlew :core:data:testDebugUnitTest`.
