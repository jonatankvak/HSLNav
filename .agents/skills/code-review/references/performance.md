# Pass 3: Performance (Compose, MapLibre & Android Runtime)

Focus on measurable runtime bottlenecks: unnecessary recompositions, jank/frame
drops, main-thread stalls, excessive allocations, and battery/memory pressure.

## 1. Jetpack Compose Recomposition & Stability

*(Pair with the official `jetpack-compose-performance` skill when installed,
and follow its Strong Skipping Mode guidance over generic stability myths.)*

- **Strong Skipping Mode & skipping trade-offs**:
  - Under Strong Skipping Mode, composables with unstable parameters (including
    standard `kotlin.collections.List`) already skip via `O(1)` instance
    equality (`===`). Do **not** blindly flag `List` parameters or recommend
    adding `@Immutable`/`@Stable`/`ImmutableList` to collection-holding models
    (which replaces `O(1)` `===` with `O(N)` structural `.equals()`).
  - Focus instead on making composables cheap, avoiding unnecessary allocations
    that break `===`, passing narrow slices of state to leaf composables rather
    than whole `ExploreUiState` objects, and deferring rapid state reads out of
    composition.
- **Expensive work during composition & computed `UiState` getters**:
  - Filtering, sorting, grouping (`StationGrouping`), distance calculations,
    Regex compilation, date formatting, or `FeatureCollection` construction
    running directly in a `@Composable` without `remember(keys)` — **including
    via unmemoized `val ... get()` properties on `@Immutable` `UiState`
    classes** that re-run and reallocate collections on every read (and check
    for redundant passes, like calling `groupNearbyByStation()` twice).
- **Over-recomposition from rapid state changes & subcomposition**:
  - Scroll position, `BottomSheetScaffold` / `SheetState.requireOffset()`, drag
    gestures, animations, or camera movement read directly in composition
    instead of deferred to layout/draw phases (`Modifier.layout { ... }`,
    `Modifier.offset { ... }`, `Modifier.graphicsLayer { ... }`,
    `drawBehind { ... }`, or `derivedStateOf { ... }`).
  - Verify rapidly animating/dragging overlays are isolated in their own
    composable scope so they do **not** recompose heavy siblings such as
    `TransitMap` / `MaplibreMap` on every frame.
  - Avoid `BoxWithConstraints` / `SubcomposeLayout` in hot paths or lazy items,
    and avoid backwards writes (`Read -> Write` within the same composition
    pass or `Composition Read -> Layout/Draw Write`).
- **Lazy layouts (`LazyColumn`, `LazyRow`, `LazyVerticalGrid`)**:
  - Every `items(...)` / `itemsIndexed(...)` call in a lazy layout should supply
    both a primitive, unique `key = { ... }` (never list index) and
    `contentType = { ... }` so composition slots are reused during scrolling.
  - For small, bounded collections (e.g., 1–10 fixed chips/items), prefer a
    plain `Row`/`Column` over lazy virtualization unless horizontal overflow
    scrolling is needed.
  - Avoid querying `CompositionLocal`s inside individual lazy item composables
    when they can be resolved once in the parent container, and avoid nesting
    same-orientation scrollables.
- **Lambda allocations & state reads**:
  - Avoid creating heavy objects/modifiers/brushes inside hot draw loops or
    per-frame animations without caching (`Modifier.drawWithCache`).

## 2. MapLibre Compose (`:core:maps`) Performance

- **GeoJSON & `FeatureCollection` churn**:
  - Converting domain models (`TransitMapItem`, `TerritoryOverlay`,
    `JourneyTrail`) into GeoJSON `FeatureCollection`s must be memoized with
    tight `remember(...)` keys so unrelated UI changes (e.g., selecting a chip
    or sheet expansion) do not re-serialize untouched layers.
- **Layer & source stability**:
  - Avoid recreating `rememberMapState` or re-adding map sources/layers on
    recomposition; keep `BaseStyle` URI and `MapUiOptions` stable/remembered.
  - Check whether frequent updates (like live GPS puck updates during journey
    recording) trigger full rebuilds of static layers (territories, catalog
    stops) instead of updating only the user/trail source.
- **Camera animations**:
  - Guard `animateCamera` effects so rapid GPS jitter or recompositions do not
    cancel and restart animations continuously.

## 3. Main Thread, ANR, Memory & Battery

- **Main-thread stalls**:
  - Loading/parsing bundled JSON or GeoJSON assets
    (`helsinki_territories.geojson`, `helsinki_offline_stops.json`,
    `offline_mode_catalogs.json`) on the main thread during `ViewModel.init` or
    composition (note: `ExploreViewModel.init` / synchronous repository calls
    run on the caller's thread — check whether heavy asset parsing is deferred
    or offloaded to `Dispatchers.Default`/`Dispatchers.IO`).
  - Large synchronous Room queries or file I/O on the main thread.
- **Database & algorithmic complexity**:
  - N+1 Room queries inside loops (prefer batched `IN (...)` queries or joins).
  - Unindexed Room lookups/deletes on growing cache or journey tables.
  - O(N * M) scans in hot paths (e.g., matching stops against territory
    polygons or checking discovery sets using `List.contains` instead of
    `Set<String>`).
- **Memory & battery**:
  - Unbounded in-memory caches or growing lists of GPS path points without
    decimation/bounds.
  - Location listeners or animations left active when the app is backgrounded
    (must pause with lifecycle).
  - Large bitmaps/vector assets decoded repeatedly without caching.
