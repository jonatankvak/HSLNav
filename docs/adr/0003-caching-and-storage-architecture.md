---
status: accepted
---

# Caching and storage architecture

HelStop separates all data into four explicit durability tiers—**durable user data**, **disposable API caches**, **bundled static assets**, and **derived state**—and unifies all disposable API caching inside Room (`:core:database`) while removing Apollo's normalized in-memory cache so `:core:network` remains a stateless GraphQL/HTTP transport layer. Previously, nearby-transit caching relied on an Apollo `MemoryCacheFactory` with a hidden 120-second `@cacheControlField` directive in `extra.graphqls`, manual `doNotStore(true)` + `apolloStore.writeOperation(...)` writes, unbucketed raw GPS coordinates, and keyless-only offline fallback, while mode stop catalogs bypassed Apollo and cached forever in Room with no TTL check. Moving every caching policy, TTL, spatial bucket, and fallback ladder into explicit Kotlin code backed by Room eliminates hidden schema-level cache rules, preserves recently fetched nearby stops across process restarts and Metro tunnels, and gives downstream refactors (`JON-34`, `JON-45`, `JON-46`) a single unambiguous contract.

## Data Classification & Caching Policy

| Data Domain | Classification | Storage Layer | Freshness TTL & Eviction | Fallback Ladder |
|---|---|---|---|---|
| **Accepted Journeys** (visited stops, path points and rides) | Durable user data | Room durable tables (`:core:database`) | Never expires; mutated only by journey acceptance or explicit user reset | Authoritative source of truth (no remote source) |
| **Ongoing Journey** (player locations, nearby vehicle positions, answers) | Durable user data | Room durable tables (`:core:database`) | Kept until the player has seen the result; vehicle positions are deleted when it is accepted | Authoritative source of truth (no remote source) |
| **Mode Stop Catalogs** (Metro, Commuter Rail, Tram, Ferry) | Disposable API cache | Room cache tables (`:core:database`) | **30-day** fresh TTL checked via `updatedAtEpochMillis`; stale-while-revalidate refresh inside `:core:data`, once per app process when **Progression** first observes the catalogs (`JON-34`, `JON-112`); bypassable via `forceRefresh`; safe to clear | Fresh Room cache → Remote Digitransit → Stale Room cache (any age) → Bundled `offline_mode_catalogs.json` |
| **Nearby Transit** (`stopsByRadius` around Explore anchor) | Disposable API cache | Room cache table (`:core:database`) keyed by spatial bucket + radius | **15-minute** fresh TTL; **24-hour** stale retention window; prune entries older than 24h and cap at **25 LRU buckets**; bypassable via `forceRefresh`; safe to clear | Fresh Room bucket → Remote Digitransit → Stale Room bucket (≤24h) → Bundled `helsinki_offline_stops.json` *if* non-empty within radius (flagged offline) → Retryable `Connection` error |
| **Live Vehicles** and their **Vehicle Trips** | Live data | In memory (`:core:data`): vehicles for each collector, found trips shared by all of them | Stored only as part of an **Ongoing Journey**; a vehicle is dropped after 30 seconds without a message or when it moves beyond the nearby exit radius (600 m), and its collector forgets the trip after a 30-second grace window. The **200** most recently used found trips stay in the shared cache until the app stops (`JON-71`) | None. Collectors are told when the connection is lost |
| **Territories GeoJSON** (`helsinki_territories.geojson`) | Bundled static asset | Classpath resource, lazy in-memory parse | Read-only, versioned with app release | Always available |
| **Offline Fallback Snapshots** (`helsinki_offline_stops.json`, `offline_mode_catalogs.json`) | Bundled static asset | Classpath resource, lazy in-memory parse | Read-only, versioned with app release | Last-resort degraded fallback only |
| **Player Progression** (discoveries, XP, level, territory & mode progress, achievements, challenge) | Derived state | In-memory (`ProgressionEngine`) | Recomputed reactively from durable journeys + bundled territories + mode stop catalogs; never persisted | Deterministic from inputs |

## Spatial Bucketing & Fallback Rules

- **Coordinate bucketing for Nearby Transit**: Before cache lookup and before querying Digitransit `stopsByRadius`, snap `(latitude, longitude)` to a deterministic **~55m grid** (`0.0005°` latitude × `0.001°` longitude at Helsinki's `60.17°N`, shifting the query center by at most ~39m, <5% of the `800m` search radius). Compute the cache key from the snapped bucket plus `radiusMeters` (e.g., `(bucketLatE4, bucketLonE4, radiusMeters)`) and send the snapped coordinates to Digitransit so minor GPS jitter hits the cache cleanly.
- **Keyless / demo builds (`NetworkFailure.Configuration`)**: Serve the **Bundled Fallback** (`helsinki_offline_stops.json` / `offline_mode_catalogs.json`) marked as offline fallback so development and demo builds stay populated without a Digitransit API key. For **Nearby Transit** this always applies. **Mode Stop Catalogs** left in the Room cache by an earlier build with a key are still served first, at any age (`JON-112`).
- **Configured builds on network, transport, or 5xx failures**:
  - **Mode Stop Catalogs**: Serve stale Room cache of any age first; only fall back to bundled `offline_mode_catalogs.json` if Room has no rows for that mode. UI rendering never fails due to a catalog refresh error.
  - **Nearby Transit**: Serve a stale Room bucket (≤24h old) first, also flagged as an offline fallback. On a total cache miss, check bundled `helsinki_offline_stops.json`: if it contains stops within the requested radius, return them flagged as an offline fallback (allowing retry); if it contains no stops within radius (for example, outside the bundled central-Helsinki subset), return a retryable `Connection` or `ServiceUnavailable` failure rather than misleadingly showing zero stops nearby.
- **Non-retryable client/auth errors (`401`/`403`, `429`, invalid query)**: Do not silently mask invalid queries; for `401`/`403` and `429`, serve stale cache when present, flagged as an offline fallback, or surface the specific failure when no cached data exists.

## Considered Options

- **Room-unified API cache vs. keeping Apollo's normalized in-memory cache**: Apollo's normalized cache only served one read-only query (`NearbyTransitQuery`), required a Gradle compiler plugin, hid TTL configuration in `extra.graphqls`, forced manual `doNotStore(true)` + `writeOperation` validation workarounds, and lost all cached stops on process death. Removing it keeps `:core:network` stateless and concentrates every cache policy in one place.
- **Room-unified API cache vs. pure-Kotlin in-memory LRU for Nearby Transit**: A pure-Kotlin in-memory LRU map would also remove Apollo's cache plugin without adding a Room table, but nearby stops would vanish across cold starts and underground tunnel reconnects. A small Room cache table isolated in `:core:database`'s disposable cache layer gives offline continuity for minimal schema cost.
- **30-day vs. 24-hour / 7-day Mode Stop Catalog TTL**: HSL metro stations, commuter rail stations, and ferry piers change only on rare infrastructure launches or seasonal timetable shifts, and tram stops shift mainly during multi-week track works. A 30-day fresh TTL avoids unnecessary background fetches while still catching seasonal updates automatically, with `forceRefresh` available on demand.
- **Always falling back to bundled nearby stops vs. non-empty-only fallback on network error**: Bundled `helsinki_offline_stops.json` covers a curated central-Helsinki subset. Falling back unconditionally when empty would make an offline user in Espoo or Vantaa see "no stops nearby" instead of a retryable connection error; gating bundled fallback on non-empty results in radius preserves graceful central-Helsinki offline browsing without false empty states elsewhere.

## Consequences

- `:core:network` removes `apollo-normalized-cache`, its compiler plugin, `MemoryCacheFactory`, and `extra.graphqls` (`JON-46`), returning mapped DTOs directly from Digitransit with no internal caching state.
- `:core:database` separates permanent user-owned tables (`journey/`) from disposable TTL-managed cache tables (`cache/`) (`JON-45`), making it safe to wipe cache tables without ever risking accepted journeys.
- `:core:data` owns all TTL checks (using an injectable clock for deterministic unit tests), spatial bucketing, LRU cache pruning, and fallback ladders (`JON-34`, `JON-46`).
- ADR number `0002` remains reserved for `docs/adr/0002-stops-only-v1-domain-model.md` tracked in `JON-36`.
