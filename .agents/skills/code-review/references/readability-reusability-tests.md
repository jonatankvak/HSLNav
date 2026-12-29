# Pass 4 & 5: Readability, Consistency, Reusability & Test Coverage

## Pass 4: Readability, Consistency & Reusability

*(Note: `LongMethod` and `LongParameterList` in `config/detekt/detekt.yml`
ignore `@Composable` functions, so pay special attention to Compose bloat.)*

### 1. Readability & Simplicity
- **Single Responsibility**: Functions, composables, and classes do one clear
  job. Flag deeply nested control flow, multi-screen god composables, or
  ambiguous boolean flags (`isFoo`, `flag`) where an explicit sealed type or
  enum makes state self-documenting.
- **Explicit state modeling**: Prefer sealed interfaces/classes for mutually
  exclusive UI/domain states (loading, success, empty, error) instead of
  combining multiple nullable fields and boolean flags that allow invalid
  states.
- **Intent-revealing names**:
  - Match `GLOSSARY.md` terms and existing package conventions.
  - Avoid cryptic abbreviations, misleading method names (e.g., a `get*` that
    mutates state or triggers a network write unexpectedly), and stale comments
    that contradict the code.
- **Clean diff hygiene**: No leftover debug logging, commented-out code,
  dead helpers, or unticketed `TODO`s without context.

### 2. Consistency Across the Codebase
- **Follow established HSLNav conventions**:
  - Responsibility-based packages (`catalog/`, `journey/`, `nearby/`,
    `progression/`, `territory/`) and `Default*Repository` / `Room*Store` /
    `Apollo*RemoteSource` naming.
  - `internal` visibility by default for module implementation details; keep
    public module APIs minimal and deliberate.
  - Consistent error modeling (`NetworkFailure` in `:core:network`, domain
    failure / `Result` in `:core:data`, sealed `*UiState` in `:feature:*`).
  - Consistent Compose API shape: state + callbacks, `modifier: Modifier = Modifier`
    first optional parameter, `@Preview` coverage in `src/debug/`.

### 3. Reusability & Avoiding Duplication
- **No duplicated domain logic**: Flag re-implementations of shared rules
  (distance math, `StationGrouping`, transit-mode hierarchy/colors/labels,
  spatial bucketing, territory matching, or CSV/JSON codecs).
- **Right home for shared UI**:
  - Generic, brand-aligned UI primitives (buttons, tactile chips, cards, map
    HUD pills, bottom bars, motion/surface helpers) belong in
    `:core:designsystem`, not copy-pasted across features.
  - Feature-specific composables stay in `:feature:*` and should be stateless
    where practical so they can be reused and previewed independently.
- **Avoid premature abstraction**: Do not recommend abstracting two trivial
  lines into a brittle generic helper; flag duplication only when the shared
  concept has a clear single owner and changing it in one place without the
  other would cause drift or bugs.

### 4. Code Smell Baseline (Judgement Calls)

Apply Fowler's code-smell heuristics across the diff as **judgement calls**
(label as `Should Fix` or `Suggestion`, never as a mechanical rule violation).
Two rules bind this baseline: **documented HSLNav standards and ADRs override**
whenever they endorse a pattern, and **skip anything ktlint, Detekt, or
`verifyModuleBoundaries` already enforces**.

- **Mysterious Name**: a function, property, or type whose name hides what it
  does or holds → rename it; if no honest name comes, the design is murky.
- **Duplicated Code**: the same logic shape recurs across hunks or files →
  extract the shared owner and call it from both.
- **Feature Envy**: a function reaches into another object's properties more
  than its own → move the behavior onto the data it envies.
- **Data Clumps**: the same group of parameters or fields travels together
  repeatedly → bundle into a domain value type.
- **Primitive Obsession**: raw `String`/`Int`/`Double` standing in for a domain
  concept (IDs, coordinates, durations, statuses) → use or introduce a focused
  type when it prevents mix-ups.
- **Repeated Switches**: the same `when`/`if` cascade on a type or mode recurs
  in multiple places → centralize via polymorphism, sealed hierarchy method, or
  one shared lookup.
- **Shotgun Surgery**: one logical change forces scattered small edits across
  many files → gather what changes together into a deeper module.
- **Divergent Change**: one class or file changes for several unrelated reasons
  → split along cohesion boundaries.
- **Speculative Generality**: abstractions, parameters, or extension hooks added
  for hypothetical future needs not in the ticket/spec → delete and inline until
  a real second use case exists.
- **Message Chains**: long `a.b.c.d()` navigation coupling a caller to deep
  internal structure → hide the walk behind one method on the owning object.
- **Middle Man**: a class or wrapper that mostly forwards calls onward without
  hiding real complexity (fails the deletion test) → remove it and call the real
  target directly.
- **Refused Bequest**: a subtype or implementer ignores or throws on most of an
  inherited contract → replace inheritance with composition or narrow the
  interface.

---

## Pass 5: Test Coverage of Important Flows

Verify that tests protect behavior — not just line count — and actually fail if
the feature breaks.

### 1. Critical Flows to Verify
Check whether the changed code has focused tests covering the relevant flows:

- **Core happy paths**: Primary user/domain workflow end-to-end within the
  module (e.g., ViewModel state transitions, repository fetch + cache hit,
  progression computation, journey acceptance & discovery recording).
- **Caching & fallback ladders (`ADR-0003`)**:
  - Fresh cache hit (no remote call) vs. expired TTL / `forceRefresh`.
  - Remote failure falling back to stale Room cache, then Bundled Fallback
    (and returning retryable `Connection` error when Bundled Fallback has no
    stops in radius).
  - Keyless / `NetworkFailure.Configuration` serving Bundled Fallback.
  - Non-retryable `401`/`403`/`429`/invalid-query behavior.
- **Concurrency & cancellation**:
  - Overlapping requests (e.g., rapid GPS updates or retry cancelling an
    in-flight load) do not let stale responses overwrite newer state.
  - `CancellationException` propagates cleanly.
- **Domain edge cases**:
  - Empty results, invalid coordinates/radius, outside HSL Service Area
    (`City Preview`), multi-mode hubs & `StationGrouping`, zero-denominator
    progress calculations, and duplicate stop visits.
- **Room / persistence tests**:
  - Transactional atomicity, LRU pruning & stale eviction, and verifying cache
    clears never affect durable journeys.
- **Compose UI tests (`androidTest` / semantics)**:
  - For significant UI flow changes: verify key rendered states (loading,
    success, empty, offline-fallback, error/retry,
    permission-denied/provider-disabled) and key interactive flows (including
    sheet/dialog transitions) using `ExploreTestTags` / semantic matchers.
  - Check that `testTag` values remain unique across simultaneously composed
    subtrees (including offscreen sheet content) and that tests live in the
    module that owns the component under test.
  - For map overlays, floating HUD bars, and bottom action stacks, include a
    compact-phone (`360.dp × 640.dp`) Compose UI test verifying primary CTAs
    and recenter/action buttons stay visible and clickable (`>= 48.dp`).

### 2. Test Quality Checks
- **Behavior over implementation**: Tests assert observable outputs/states
  rather than brittle internal call counts or private helpers.
- **Determinism**: Uses an injectable clock, `TestDispatcher` / `runTest`,
  and fake stores/sources rather than `Thread.sleep`, real wall-clock waits, or
  live network calls.
- **No weakened assertions**: Flag tests modified merely to pass (deleted
  assertions, overly broad matchers, `@Ignore`d tests without justification).
