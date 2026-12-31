---
name: code-review
description: >-
  Conducts a structured, multi-pass Android/Kotlin/Compose code review tailored
  to HelStop. Evaluates architecture against Android best practices and project
  ADRs, bugs and concurrency/lifecycle hazards, Compose/MapLibre/runtime
  performance, readability/consistency/reusability, security/accessibility
  hygiene, and test coverage of important flows. Use when the user invokes
  /code-review or asks to review uncommitted changes, a branch, a PR, specific
  files, or a module before pushing or merging.
---

# HelStop Code Review

Perform a thorough, high-signal code review grounded in modern Android/Kotlin
best practices and HelStop's architecture (`AGENTS.md`, `GLOSSARY.md`,
`DESIGN.md`, and `docs/adr/*`).

**Review-only by default**: Do not edit code or commit changes during a review
unless the user explicitly asks to fix the findings afterward.

## Step 1: Determine review scope

Identify what is being reviewed based on the user's request:

1. **Uncommitted changes** (default when the working tree is dirty and no
   target is specified): inspect `git status -sb`, `git diff`, and untracked
   files.
2. **Branch diff before `/push`** (default when the working tree is clean on a
   feature branch): inspect `git diff origin/main...HEAD` and
   `git log --oneline origin/main..HEAD`.
3. **Pull Request**: inspect the PR diff and metadata (title, linked Linear
   issue, description, changed files).
4. **Targeted files / module / full-codebase audit**: read the requested files
   or modules directly.

Always read full surrounding context of changed files (and key callers/tests) —
never judge a diff hunk in isolation.

When reviewing a `jon-<id>-*` branch, a PR, or work tied to a Linear issue or
spec, also pull the originating issue (`read_issue` / Linear MCP) or spec so
Pass 6 can verify spec and scope fidelity against its acceptance criteria.

## Step 2: Skip what automated checks already enforce

Do **not** waste review space on issues already caught deterministically by
Gradle/CI unless they are bypassed, suppressed, or newly baselined:

- Formatting & imports (`./gradlew ktlintCheck`)
- Module dependency graph & Apollo/Room classpath leaks
  (`./gradlew verifyModuleBoundaries`)
- Standard Detekt + `io.nlopez.compose.rules` checks enabled in
  `config/detekt/detekt.yml` (modifier naming/order/missing/reused,
  `RememberMissing`, `MutableStateAutoboxing`, `ViewModelForwarding`,
  `CompositionLocalAllowlist`)
- Android team practices in `config/detekt/android-practices.yml`: hardcoded
  dispatchers, own `CoroutineScope`s, `GlobalScope`, `runBlocking`, swallowed
  cancellation, `SharedPreferences`, `JobService`, and `PendingIntent.getService`
- Disk use on the main thread directly by our own code, from `MainActivity` to the
  end of the Reward Reveal (`MainThreadRule` in `JourneyLoopTest`, on `main`).
  Still check calls into libraries that use the disk, `HelStopApplication.onCreate`,
  live journeys and `src/release`
- Raw `Color(0x...)` outside `:core:designsystem` and banned M3 containers
  (`DesignTokenGuardrailTest`)

**Watch specifically for Detekt blind spots in this repo**:
- `UnstableCollections` is disabled in `config/detekt/detekt.yml`.
- `LongMethod` and `LongParameterList` ignore `@Composable` functions.
- Any new entries added to `detekt-baseline.xml` or `@Suppress(...)` annotations
  deserve scrutiny.

If helpful and fast, note whether local checks appear to be passing or suggest
running `./gradlew verifyModuleBoundaries ktlintCheck detekt test lint`.

## Step 3: Load only the relevant checklists & Android CLI skills (progressive disclosure)

Read the reference files under `references/` that apply to the touched layers:

| Reference | When to load |
| :--- | :--- |
| [architecture-and-domain.md](./references/architecture-and-domain.md) | Always for feature, data, database, network, app, or design-system changes |
| [correctness-and-bugs.md](./references/correctness-and-bugs.md) | Always |
| [performance.md](./references/performance.md) | Any change touching Compose UI, `:core:maps`, Room/JSON parsing, coroutines/Flow, or location/animations |
| [android-practices.md](./references/android-practices.md) | Any change to production Kotlin; also before calling something an Android best practice |
| [readability-reusability-tests.md](./references/readability-reusability-tests.md) | Always |

### Official Android CLI specialist skills (when installed)

In addition to the HelStop references above, load the matching official Google
Android skills installed globally via `android skills add` whenever the diff
touches their domain (and read their referenced `references/*.md` files before
flagging findings they govern):

| Official skill | Trigger condition |
| :--- | :--- |
| `jetpack-compose-performance` | Diff touches `@Composable` UI (`:feature:*`, `:core:designsystem`, `:core:maps`) — authoritative for Strong Skipping Mode, phase deferral, `Lazy*` `key`/`contentType`, `BoxWithConstraints`, and backwards writes |
| `anr-audit-and-fix` *(Path A)* | Diff touches ViewModels, `:core:data`, `:core:database`, `:core:network`, or asset/file I/O — static main-thread blocking proof |
| `edge-to-edge` | Diff touches `MainActivity`, screens, bottom sheets, HUDs, or bottom bars — system-bar insets, IME `adjustResize`, and legibility |
| `android-permissions-security` | Diff touches `AndroidManifest.xml`, location services, or runtime permissions — 3-state permission flow, foreground/background location split, and manifest security |

If one of these skills is not yet installed in the local agent environment,
continue using the HelStop `references/*.md` checklists and mention the one-line
install command at the end of the report:

```bash
android skills add jetpack-compose-performance && android skills add anr-audit-and-fix && android skills add edge-to-edge && android skills add android-permissions-security
```

## Step 4: Execute isolated review passes

Run these six passes distinctly — do not collapse them into a single skim:

1. **Architecture, Domain & Platform Hygiene** — Android UDF/Clean Architecture
   alignment, module responsibilities, `ADR-0003` durability/cache tiers,
   `GLOSSARY.md` language, product scope guardrails, accessibility, edge-to-edge
   insets, and Reduced Motion.
2. **Bugs, Concurrency, Lifecycle & Security** — Logic errors, edge cases,
   coroutines cancellation/races, `StateFlow` atomicity, Android lifecycle &
   process death, Room migrations/transactions, fallback ladders, and
   secrets/permissions safety.
3. **Performance** — Compose recomposition/stability, `Lazy*` keys, deferred
   reads, `collectAsStateWithLifecycle`, MapLibre GeoJSON/layer rebuilds,
   main-thread I/O, ANR and memory-leak risks.
4. **Readability, Consistency & Reusability** — Clarity, SRP, oversized
   composables, naming consistency, duplicated domain/mapping logic, proper
   reuse across `:core:designsystem`, `:core:model`, and `:feature:*`, and the
   Fowler code-smell judgement baseline in `readability-reusability-tests.md`.
5. **Test Coverage of Important Flows** — Whether unit/UI/instrumented tests
   actually cover happy paths, failure/fallback ladders, concurrency/edge cases,
   and state transitions without brittle mocks or weakened assertions.
6. **Spec & Scope Fidelity** *(when a linked `JON-*` issue or spec exists)* —
   Verify the diff independently against the originating ticket/spec:
   - Missing or partially implemented requirements / done-when criteria.
   - Scope creep: behavior not requested by the ticket or touching deferred
     features (`AGENTS.md`).
   - Requirements implemented differently than specified.
   Quote the exact issue/spec line for every finding. Skip cleanly with *"No
   linked issue/spec"* when reviewing ad-hoc changes with no spec.

### Optional parallel fan-out for large reviews

When a diff exceeds ~400 changed lines or spans 3+ modules, you may fan out
read-only subagents (one per pass or per module group — keeping **Spec & Scope
Fidelity** isolated from standards/bug passes so neither axis masks the other)
using the loaded checklists, then synthesize and deduplicate their findings in
Step 5.

## Step 5: Self-refutation & confidence gate (mandatory)

Before writing the final report, challenge **every** candidate finding:

1. **Verify in code**: Re-read the exact lines, callers, and related tests.
   Confirm the issue is real and not already handled upstream, downstream, or by
   a framework guarantee (for example, `remember(list)` uses structural
   equality on `data class` elements).
2. **Respect intentional milestone stubs**: Check KDoc, `AGENTS.md`, and
   `FIRST_PLAYABLE.md` before flagging unwired future hooks
   as bugs. Only flag them if they violate a current contract or break an
   active flow.
3. **Score confidence (0–100)**:
   - **>= 80 (Report)**: Concrete, verified in code, with a clear failure mode,
     architectural violation, measurable performance risk, or meaningful test
     gap.
   - **< 80 (Drop or downgrade)**: Speculative, stylistic preference, or
     already covered by ktlint/Detekt/tests. Drop false positives entirely; only
     keep genuinely useful optional ideas as **Nit / Suggestion** if brief.
4. **Check for suppressed issues**: Explicitly inspect any newly added
   `@Suppress`, `detekt-baseline.xml` entries, disabled tests (`@Ignore`), or
   broad `catch (Throwable/Exception)` blocks.

## Step 6: Output format

Be direct, constructive, and specific. Cite exact `file:line` paths and concrete
fixes. Never pad with generic praise or empty categories.

```markdown
## Code Review Summary

- **Scope**: <branch / PR / files reviewed>
- **Verdict**: `Approve` | `Approve with suggestions` | `Request changes`
- **Risk level**: `Low` | `Medium` | `High`
- **Overview**: <2–3 sentences summarizing the change and the main themes>

### Must Fix (Blocking)
<!-- Bugs, data-loss risks, architectural/ADR violations, security flaws, broken tests -->
- **[Category] `path/to/File.kt:42`** — **<Short title>**
  - *Why*: <Concrete failure scenario or invariant violated>
  - *Fix*: <Actionable recommendation>

### Should Fix (Important)
<!-- Performance bottlenecks, maintainability/reusability issues, missing tests for critical flows -->
- **[Category] `path/to/File.kt:88`** — **<Short title>**
  - *Why*: <Impact>
  - *Fix*: <Actionable recommendation>

### Suggestions / Nits (Optional)
<!-- Minor readability improvements or polish; omit section if none -->
- **[Category] `path/to/File.kt:15`** — <Concise note>

### Spec & Scope Fidelity
<!-- Omit if no linked JON-* issue or spec applies -->
- **Source**: `JON-<id>` / `<spec path>`
- **Status**: <All acceptance criteria satisfied | Missing requirements / scope creep / mismatches with quoted spec lines>

### Test Coverage Assessment
- **Covered**: <Key flows verified by existing/new tests>
- **Gaps**: <Important flows missing tests, or "None identified">

### Verified Clean
- <Brief bullets naming the key areas checked and confirmed solid>
```

## Complementary specialist skills (on-demand)

For deeper platform work outside normal code review—such as live Perfetto
traces (`android-profiler`), R8 keep-rule audits once minification is enabled
(`r8-analyzer`), or deep-link/Intent auditing (`android-intent-security`)—run
`android skills list` and install them as needed.
