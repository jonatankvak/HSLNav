# HelStop Agent Guide

Read this file before planning or editing the project. For deeper product context, read `PRODUCT_BRIEF.md` and `FIRST_PLAYABLE.md`.

## Product overview

HelStop is a public-transport exploration game for the Helsinki region. It is not primarily a route planner or turn-by-turn navigation app.

The core promise is:

> Travel around Helsinki. Discover the network. Build a personal map of everywhere you have been.

Completed journeys reveal stops and stations, and advance Territory and Mode Stop Catalog progress. They also contribute to XP, achievements, and suggested challenges. Accepted journeys are immutable, and progression is derived from them (`docs/adr/0002-stops-only-v1-domain-model.md`). Live journeys are made of rides matched to real HSL vehicles (`docs/adr/0004-ride-based-journeys.md`).

Product principles:

- Keep real-journey interaction minimal.
- Encourage curiosity and breadth of exploration.
- Make personal progress meaningful without competition.
- Keep journey detection and rewards understandable and correctable.
- Never incentivize unsafe travel, fare evasion, or disruptive behavior.

## Current milestone

The project is building a first playable that tests whether completing a real transit journey and revealing the network is rewarding enough to inspire another journey.

Core loop:

`Explore -> Start -> Ride -> Finish -> Verify -> Reveal rewards -> Updated map and profile`

The first playable includes live journeys with ride matching, personal discovery progress, a discovery map, simple XP and achievements, journey results, profile, and one suggested challenge.

Deferred until the core loop is proven:

- Rewards and map discovery for routes and route segments, and XP for first-time transport modes
- Route planning and turn-by-turn navigation
- Detecting a journey without the player tapping Start
- User-facing live vehicle tracking
- Accounts and cloud sync
- Social feeds, leaderboards, and monetary rewards

`PRODUCT_BRIEF.md`, `FIRST_PLAYABLE.md`, `DESIGN.md`, this file, Penpot, and the Notion tracker are the current sources of truth.

## Explore experience

Explore is the default screen and emotional center of the product. It combines:

- An edge-to-edge map and current location
- Nearby HSL stops and stations
- Clear discovered and undiscovered network styling
- Exploration progress and transport-mode filtering
- A suggested challenge and player level
- A prominent Start journey action, after which Explore shows the ongoing journey
- Primary navigation to journeys and profile

Keep route planning, departure boards, and visible live vehicles out of the first Explore version. Live vehicle positions may be used behind the scenes to match rides.

## Data and maps

- MapLibre Compose with OpenFreeMap (`liberty` daylight basemap) renders the basemap and interactive map layers in `:core:maps`.
- HSL/Digitransit is the authoritative source for transit stops, stations, routes, patterns, and modes.
- Stable remote identifiers should be preserved for discovery history.
- Locations may support multiple transport modes; do not infer mode from a display name. Multi-mode hubs follow the transit-hierarchy color precedence defined in `DESIGN.md`.
- API and map credentials must come from local or environment configuration and must never be committed.
- Diagnostics are sent only with the player's consent, and only what `docs/privacy/diagnostics.md` lists. Read its rules before you log, send, or store anything new about the player. Location is kept on the phone for now, which is not a permanent rule.

## Design direction

The approved direction is **Helsinki Street Tactile** — a bold daylight urban street aesthetic defined in `DESIGN.md`:

- Warm concrete/paper surfaces (`#F6F4EE` / `#FFFFFF`) with crisp `1.5dp` asphalt ink borders (`#14191F`) and tactile `3dp` bottom-lip shadows on primary actions and key chips.
- Vibrant Helsinki Tram Green (`#008552`) primary actions, authentic HSL transport-mode colors (Metro Orange `#FF6319`, Tram Green `#008552`, Bus Blue `#006CB5`, Commuter Rail Violet `#7D3B8A`, Ferry Cyan `#00B9E4`), electric Reward Gold (`#FFB800`) for XP/levels/achievements, and Live Coral (`#D93829`) for ongoing journeys.
- Bundled **Space Grotesk** (display/headings/metrics with `tnum`) and **Plus Jakarta Sans** (body/lists).
- Pure-Compose game-like motion (tactile press physics, living map beacons, tap-to-skip choreographed Journey Reveal, snappy springs) plus structured haptics, always respecting Android Reduced Motion.
- Dark Mode is deferred until post-First-Playable.

Penpot source:

- [HelStop — Explore](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=48990264-9594-81a5-8009-2ed390077c74&page-id=51be3c51-43df-80c3-8009-217dd550f3ba): Explore, the ongoing journey on every tab, and the rewards
- [HelStop — Journey](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=af0d4999-2a12-80e9-8009-2ed390a50478&page-id=af0d4999-2a12-80e9-8009-2ed390a50479): journey history and journey details
- [HelStop — Profile](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=48990264-9594-81a5-8009-2ed390b98fa9&page-id=48990264-9594-81a5-8009-2ed390b98faa): Profile, diagnostics consent, and the privacy notice
- [HelStop Design System](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=f432ccc7-88a4-805f-8009-217dea1b9118&page-id=51be3c51-43df-80c3-8009-217dd550f3ba): tokens and components
- [HSLNav — First Playable](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=569269c4-3cd3-806d-8009-218f4d071ce9&page-id=51be3c51-43df-80c3-8009-217dd550f3ba): the first version of the core loop, kept unchanged as history. Do not build from it

Working with Penpot via MCP:

- Prefer `penpot-api` (`penpot_get_file_summary`, `penpot_get_page_tree`, `penpot_find_shapes`, `penpot_get_tokens`, `penpot_get_components`, `penpot_get_board_thumbnail`) for read-only inspection so parallel agents do not contend over browser sessions.
- For canvas writes or full-resolution `export_shape`, call `penpot_ensure_session` with the target file URL first to obtain a dedicated `sessionId`, pass that `sessionId` to `penpot` tools, and use `penpot_recover_session` if a session stalls.

Implementation should use Jetpack Compose, Material 3, edge-to-edge layouts, correct system insets, and accessible touch targets (`>= 48dp`). Consume all colors through `HelStopTheme.colors` in `:core:designsystem` (enforced by `DesignTokenGuardrailTest` and `HelStopColorContractTest`) and translate the Penpot design into reusable components and theme tokens rather than literal canvas coordinates.

## Project tracking

Active implementation work is tracked in Notion rather than an in-repository checklist.

- HSLNav Tasks: https://app.notion.com/p/059c5922c2bf4f6f83f7e199c8612a8f

Check the tracker before starting a new feature and keep task status aligned with completed work.

## Agent skills

### Issue tracker

Linear team `JON` (PRs live on GitHub). See `docs/agents/issue-tracker.md`.

### Domain docs

Single-context (`GLOSSARY.md` and `docs/adr/` at the repo root). See `docs/agents/domain.md`.

## Architecture

HelStop uses feature and core modules so the first playable can grow without coupling transport, persistence, and UI concerns. Keep module APIs narrow and introduce another module only when it has clear ownership and a useful build boundary.

```text
:app                Application, composition root, platform configuration, the Ongoing Journey service, and the Journey Strip
:feature:explore    Explore map, Explore Panel, Reward Panel, navigation destination, and feature-owned UI state
:feature:journey    Journey history and details
:feature:profile    Level, XP, mode, Territory, and Achievement progress, and the full progress reset
:core:designsystem  Shared Compose theme and reusable visual primitives
:core:location      Device location stream over Play Services fused location
:core:maps          MapLibre Compose wrapper, basemap styling, and map overlays
:core:common        Coroutine scope and dispatchers injected by every other module
:core:data          Repositories, ride matching, Ongoing Journey tracking, progression derivation, bundled assets, and mapping
:core:database      Room durable journey store and local API cache persistence
:core:network       Apollo, Digitransit operations, the HSL live vehicle feed, and their mapping to domain models
:core:model         Stable, platform-independent domain models
:core:testing       Test-only fake repositories and Helsinki domain fixtures
```

Dependency direction is `app -> feature -> data -> {network, database, location}`, with `:core:model` and `:core:common` shared downward as needed. Feature modules apply the `helstop.android.feature` convention plugin and opt into `:core:maps` only when rendering maps. Apollo-generated types never leave `:core:network` and Room types never leave `:core:database`; MQTT client types never leave `:core:network`; Play Services types never leave `:core:location`; feature modules receive Kotlin `Result` values containing domain models and define their own UI state. Run `./gradlew verifyModuleBoundaries` to enforce the approved dependency graph, block `:feature:* -> :feature:*` edges and `:core:network`/`:core:database`/Apollo/Room/MQTT classpath leaks, and keep `:core:testing` strictly in test configurations. Use canonical domain terminology from `GLOSSARY.md` across code, tests, and documentation.

Existing conventions:

- Log what helps to find a bug through `Diagnostics` from `:core:common`. Only `:app` knows PostHog
- Injected `@ApplicationScope`, `@IoDispatcher`, and `@DefaultDispatcher` from `:core:common`; no other class creates a process-lived scope or names `Dispatchers.IO` or `Dispatchers.Default`
- `config/detekt/android-practices.yml` enforces Android team practices with type information. A justified exception gets a `@Suppress` with a comment that explains it, never a baseline entry. What tools cannot check is in `.agents/skills/code-review/references/android-practices.md`
- Production code has nothing that only tests use, such as a no-op implementation or a default argument for a dependency. Test doubles belong in `:core:testing`; detekt forbids their usual names elsewhere
- Repositories are safe to call from the main thread: they move disk access and progression work to a background thread themselves
- Immutable `StateFlow` UI state from ViewModels
- Lifecycle-aware state collection in Compose
- Sealed UI states for loading, permission, tracking, and error conditions
- Edge-to-edge enabled at the activity level

Keep networking and persistence outside Composables. Prefer responsibility-based packages inside each module; new Gradle modules still require a clear ownership or build-boundary benefit.

## Development workflow

- **Starting work**: Use the `kickoff-work` project skill ([`.agents/skills/kickoff-work/SKILL.md`](.agents/skills/kickoff-work/SKILL.md)) to pull Linear issue context, link the issue, and create a compliant worktree/branch (`jon-<id>-<short-kebab-description>` or `release/<versionName>-<versionCode>` for `app/version.properties`-only version bumps).
- **Reviewing changes**: Use the `code-review` project skill ([`.agents/skills/code-review/SKILL.md`](.agents/skills/code-review/SKILL.md)) to run a structured multi-pass review (architecture/domain, bugs/concurrency/lifecycle, Compose/MapLibre performance, readability/reusability, and test coverage) paired with the globally installed official Android CLI specialist skills (`jetpack-compose-performance`, `anr-audit-and-fix`, `edge-to-edge`, `android-permissions-security`).
- **Committing, verifying, and opening PRs**: Use the `push` project skill ([`.agents/skills/push/SKILL.md`](.agents/skills/push/SKILL.md)). Agents must **only** commit changes through `/push` — it runs required checks (`./gradlew verifyLocal`: `verifyModuleBoundaries`, `ktlintCheck`, `detekt`, `test`, `lint`, `assembleDebug`, and `:app:assembleRelease`), captures before/after UI screenshots when applicable, pushes, opens a PR titled `JON-<id> - <short description>` (or `Release v<versionName>-<versionCode>`), and on major updates runs a fresh read-only `code-review` subagent against the PR diff. For changes that are hard to follow it also attaches a video made with the `explainer-video` project skill ([`.agents/skills/explainer-video/SKILL.md`](.agents/skills/explainer-video/SKILL.md)). See `docs/adr/0001-ci-cd-verification-and-release-pipeline.md`.

Common verification commands:

```bash
./gradlew verifyLocal          # boundaries, ktlint, detekt, test, lint, assembleDebug, :app:assembleRelease
./gradlew verifyModuleBoundaries
./gradlew ktlintCheck
./gradlew ktlintFormat
./gradlew detekt
./gradlew test
./gradlew lint
./gradlew assembleDebug
```

Instrumented tests require a connected device or emulator (run before opening an `agent-device` session on the same emulator, since `agent-device` and `GrantPermissionRule` both claim Android's single `UiAutomation` slot):

```bash
./gradlew connectedAndroidTest
```

For visual changes, compare the running compact-phone layout with Penpot and verify success, loading, empty, permission-denied, provider-disabled, and network-error states as applicable.

## Working rules

- Read the product brief and first-playable document before expanding scope.
- Preserve existing user changes; the worktree may already be dirty.
- Never reset or discard unrelated edits.
- Do not commit credentials, local configuration, generated output, or IDE-local files.
- Keep changes modular and add focused tests for behavior changes.
- Test live journeys without travelling with the fake-ride tool in debug builds (`app/README.md`).
- Do not introduce deferred product features merely because an API supports them.
- Update this file only when a durable product, architecture, design, or workflow decision changes. Do not use it as a progress log.
