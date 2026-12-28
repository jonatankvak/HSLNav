# Pass 2: Bugs, Concurrency, Lifecycle & Security

Hunt for concrete runtime failures, subtle edge cases, concurrency races,
lifecycle bugs, data-corruption risks, and security/privacy gaps.

## 1. Kotlin Coroutines & Flow Hazards

- **`CancellationException` swallowing (Critical)**:
  - Check every `catch (e: Exception)`, `catch (e: Throwable)`, and
    `runCatching { ... }` inside `suspend` functions or coroutine builders.
  - `CancellationException` **must** be rethrown (`catch (e: CancellationException) { throw e }`),
    otherwise structured cancellation breaks silently.
- **Race conditions & stale updates**:
  - When multiple async loads can overlap (e.g., GPS updates, filter switches,
    retries), check whether earlier in-flight requests are cancelled or
    serialized (`Job` cancellation, `collectLatest`, `flatMapLatest`, request
    generation checks) so stale responses cannot overwrite newer state.
  - Check `loadJob?.cancel()` vs concurrent mutations: does updating `_uiState`
    before launching vs inside the coroutine leave loading/selection state
    consistent if the coroutine fails or is cancelled?
- **Non-atomic `StateFlow` updates**:
  - Prefer `_uiState.update { current -> ... }` over
    `_uiState.value = _uiState.value.copy(...)` to prevent lost updates under
    concurrent emissions.
- **Unstructured / leaking scopes & testability**:
  - Detekt forbids `GlobalScope` and own `CoroutineScope(...)`s in production
    code. Check that each `@Suppress` for them has a reason that still holds.
  - Prefer caller-owned scopes (`suspend` functions or cold `Flow`s cancelled
    by `viewModelScope`, `lifecycleScope`, or a `Service` scope in
    `onDestroy()`). When a singleton genuinely needs process-lived work (e.g.,
    shared `shareIn` stream or async log writer), inject a DI-managed
    `@ApplicationScope` (`SupervisorJob() + Dispatchers.Default`) and pass
    `backgroundScope` in `runTest` so never-ending coroutines are
    auto-cancelled. Prefer event/signal-driven loops over unconditional
    polling.
  - Check `SharingStarted`: prefer `WhileSubscribed(5_000)` over `Eagerly` in
    ViewModels when upstream flows hold sensors/DB listeners.
- **Single-MQTT-connection invariant**:
  - Any foreground vehicle collector (such as `FieldRecordingRunner`) must yield
    whenever `OngoingJourneyState` is `Loading`, `TRACKING`, or `VERIFYING` so
    the app never opens two simultaneous MQTT connections to HSL.
- **Wrong dispatcher**:
  - Blocking I/O, Room calls (if non-suspend), file/asset reads, or heavy
    GeoJSON/JSON parsing must not block `Dispatchers.Main`.

## 2. Android Lifecycle, Configuration Changes & Process Death

- **Compose Flow collection**:
  - Always use `collectAsStateWithLifecycle()` (not `collectAsState()`) for
    ViewModel/repository flows so upstream work stops when backgrounded.
- **Side-effect traps in Compose**:
  - `LaunchedEffect` / `DisposableEffect` keys: missing keys cause stale
    closures or skipped re-runs; overly volatile keys (unstable objects,
    recreated lambdas) cause repeated restarts/animations.
  - Capture changing callbacks inside effects via `rememberUpdatedState` when
    the effect should not restart on callback change.
  - Every listener/observer registered in `DisposableEffect` (location updates,
    lifecycle observers, receivers) must be unregistered in `onDispose`.
  - One-shot events and boolean latch guards (e.g., `hasCenteredOnUser`,
    `recenterRequest`, snackbar/navigation triggers): verify they are not
    prematurely tripped by non-null default/placeholder values (like
    `HelsinkiCenter` before a real GPS fix), re-fired on configuration change,
    or dropped before collection.
  - **Dead / unwired UI state fields**: Check that state flags plumbed from
    domain/ADR contracts into `UiState` (such as `isOfflineFallback`, error
    reasons, or retryability) are actually rendered by the UI rather than
    silently ignored.
- **Configuration change / process death**:
  - Check whether `remember` should be `rememberSaveable` for transient UI
    state that should survive rotation, or hoisted to ViewModel /
    `SavedStateHandle`.
  - Check `Activity` / `Context` references are never leaked into ViewModels,
    repositories, or long-lived singletons.

## 3. Data, Room & Network Correctness

- **Room schema & migrations**:
  - Any `@Entity` schema change requires bumping `@Database(version = ...)` and
    handling migrations carefully.
  - **Never** use `fallbackToDestructiveMigration()` on durable user journey
    tables (`ADR-0003`) without protecting user data.
  - Multi-table writes (e.g., journey + visited stops + path points, or cache
    bucket + cache items) must run atomically inside `@Transaction` /
    `withTransaction`.
  - Check foreign keys, `ON DELETE CASCADE`, and indices on columns used in
    `WHERE`, `JOIN`, or `ORDER BY` (especially LRU eviction / TTL pruning).
- **Serialization & parsing**:
  - Missing/null GraphQL fields, unknown enum values (e.g., new HSL transport
    mode strings), malformed coordinates (`NaN`, `Infinity`, out-of-range
    lat/lon), empty strings, or duplicate IDs from remote responses.
  - `kotlinx.serialization` throws `SerializationException` on non-finite
    `Float`/`Double` (`NaN`, `Infinity`) by default per RFC 8259: sanitize raw
    sensor values to `null` before encoding, and catch `SerializationException`
    per diagnostic event so one bad sample cannot crash the app.
- **Logic & boundary conditions**:
  - Empty collections (`first()`, `maxOf()`, division by zero when catalog count
    or territory threshold is `0`).
  - Off-by-one checks on TTL boundaries (`<` vs `<=`), LRU caps, distance
    radii, and polygon/coordinate bounds.
  - Time math: use injectable clock (`DeviceClock` in `:core:data`) / monotonic time appropriately;
    watch for wall-clock jumps or negative elapsed durations.
  - Multi-mode stops & Station Grouping: verify deduplication preserves
    deterministic ordering, merged modes, and nearest distance.

## 4. Security, Privacy & Configuration Safety

- **No hardcoded secrets**: Digitransit API keys, tokens, or keystore passwords
  must come from local/environment config (`BuildConfig` / DI) and never be
  committed or logged.
- **Location & permissions**:
  - Graceful handling of denied, coarse-only, revoked-at-runtime, and
    provider-disabled location states (no `SecurityException` crashes).
  - Avoid logging raw user GPS coordinates or PII in release builds.
- **Android manifest & intents**:
  - Check `android:exported`, intent extras validation, and minimal permissions.
