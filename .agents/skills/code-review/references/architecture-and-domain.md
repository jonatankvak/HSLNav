# Pass 1: Architecture, Domain & Platform Hygiene

Check the changes against modern Android architecture best practices and
HelStop's documented contracts (`AGENTS.md`, `GLOSSARY.md`, `DESIGN.md`,
`docs/adr/*`).

## 1. Android Architecture & Layer Boundaries

- **Unidirectional Data Flow (UDF)**:
  - State flows down from ViewModel (`StateFlow<ImmutableUiState>`) to UI;
    user events flow up via callbacks/lambdas.
  - No business logic, networking, database access, or complex domain
    computations inside `@Composable` bodies or `Activity`.
- **ViewModel Purity**:
  - ViewModels stay Android-UI-agnostic (no `Context`, `View`, `Activity`, or
    Compose UI types stored in ViewModel state).
  - Avoid "God ViewModels": extract pure domain/presentation logic (like
    `ExploreAreaFeed`, `ExploreStops`, `ProgressionEngine`) into
    testable, cohesive classes/functions.
  - Expose read-only `StateFlow` (`asStateFlow()` or `stateIn(...)`), never
    `MutableStateFlow`.
- **Repository & Data Source Separation**:
  - `:core:network` is a **stateless** GraphQL/HTTP transport layer returning
    `:core:model` types / typed `NetworkFailure` — no caching state, no Apollo or
    MQTT types escaping `:core:network`. `Network*` types are only for what is
    specific to the transport, never copies of `:core:model` types.
  - `:core:database` exposes narrow store/cache interfaces and keeps Room
    `@Entity` / `@Dao` / `RoomDatabase` `internal`.
  - `:core:data` owns repositories, TTL/caching policies, spatial
    bucketing, fallback ladders, and exposes Kotlin `Result` / `Flow` of domain
    models.
  - `:core:model` holds pure, framework-free domain models and pure domain rules
    (e.g., `StationGrouping`, `GeoPoint`).
- **Dependency Injection (Hilt)**:
  - Prefer constructor injection (`@Inject constructor`) and interface bindings
    (`@Binds` / `@Provides` in module DI packages); no hidden service locators
    or singletons holding short-lived state.
  - Time, dispatchers, and external clocks are injectable for deterministic
    testing (e.g., `DeviceClock` in `:core:data`).

## 2. Caching & Storage Tiers (`docs/adr/0003-caching-and-storage-architecture.md`)

- **Durable vs. Disposable separation**:
  - Permanent user data (`journey/` tables — accepted journeys, visited stops,
    path points) is strictly isolated from disposable TTL-managed API caches
    (`cache/` tables). Clearing cache must never risk user progression.
- **Explicit caching contracts**:
  - TTLs, LRU eviction limits, spatial bucketing (`~55m` grid for nearby
    transit), and `forceRefresh` behavior live in explicit Kotlin code in
    `:core:data`, never hidden in GraphQL directives or implicit memory caches.
- **Fallback ladders**:
  - Keyless/demo (`NetworkFailure.Configuration`) serves Bundled Fallback marked
    as offline fallback.
  - Network/5xx errors serve stale Room cache before Bundled Fallback; for
    Nearby Transit, only serve Bundled Fallback when non-empty within radius
    (otherwise return retryable `Connection` error so users outside central
    Helsinki do not see a misleading "0 stops nearby").
  - Auth/quota/invalid-query errors (`401`/`403`, `429`, invalid input) are not
    silently masked as empty success.
- **Derived state**:
  - Progression (discoveries, XP, level, territory/mode progress, achievements,
    suggested challenge) is derived deterministically from durable journeys +
    static assets + catalogs, not duplicated as stale persisted counters.

## 3. Domain Model & Product Scope (`AGENTS.md`, `GLOSSARY.md`)

- **No deferred scope creep**: Flag additions that introduce deferred features
  (route planning, turn-by-turn navigation, departure boards, live vehicle
  tracking, automatic background detection, accounts/cloud sync, leaderboards)
  unless explicitly requested and documented.
- **Transit data correctness**:
  - Preserve stable remote identifiers (HSL/Digitransit IDs) for discovery
    history.
  - Never infer `TransitMode` from a stop/station display name; multi-mode hubs
    must preserve all modes and apply `DESIGN.md` transit-hierarchy precedence.
  - Respect `StationGrouping` semantics (child stops sharing a parent station
    collapse into one `TransitLocation` while merging modes).
- **Ubiquitous language (`GLOSSARY.md`)**:
  - Prefer canonical terms in new code/APIs/UI (`TransitLocation`, `Station`,
    `Stop`, `Journey`, `Discovery`, `Territory`, `TrackedMode`,
    `ModeStopCatalog`, `CityPreview`, `DurableStore`, `ApiCache`,
    `BundledFallback`) over avoided synonyms (`hub`, `trip`, `district`,
    `roll-up`, `remote mode`).

## 4. UI Craft, Design System & Platform Hygiene (`DESIGN.md`)

- **Theme & tokens**: Consume colors, typography, spacing, and motion tokens
  through `HelStopTheme` in `:core:designsystem` (never hardcoded colors, font
  families, or ad-hoc spacing tokens when design tokens exist).
- **Edge-to-edge & insets**: Screens account for status bar, navigation bar,
  display cutouts, and IME insets (`WindowInsets`, `safeDrawingPadding`,
  `statusBarsPadding`, `navigationBarsPadding`) so floating HUDs, sheets, and
  bottom bars never collide with system bars.
- **Accessibility**:
  - Interactive touch targets are `>= 48.dp`.
  - Non-decorative icons/controls have meaningful `contentDescription` (or
    `null` when decorative), proper `Role` / semantics, and readable contrast.
- **Reduced Motion**: Animations and haptics check the system Reduced Motion /
  animator duration scale (`HelStopMotion`) and degrade cleanly.
- **Complete UI state coverage**: Screens handle loading, success, empty,
  permission-denied, provider-disabled, offline-fallback, and error/retry states
  as applicable.
