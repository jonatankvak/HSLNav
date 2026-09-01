# HSLNav Agent Guide

Read this file before planning or editing the project. For deeper product context, read `PRODUCT_BRIEF.md` and `FIRST_PLAYABLE.md`.

## Product overview

HSLNav is a public-transport exploration game for the Helsinki region. It is not primarily a route planner or turn-by-turn navigation app.

The core promise is:

> Travel around Helsinki. Discover the network. Build a personal map of everywhere you have been.

Completed journeys reveal stops, stations, routes, route segments, and transport modes. They also contribute to progression, achievements, and future exploration challenges.

Product principles:

- Keep real-journey interaction minimal.
- Encourage curiosity and breadth of exploration.
- Make personal progress meaningful without competition.
- Keep journey detection and rewards understandable and correctable.
- Never incentivize unsafe travel, fare evasion, or disruptive behavior.

## Current milestone

The project is building a first playable that tests whether completing a real or simulated transit journey and revealing the network is rewarding enough to inspire another journey.

Core loop:

`Explore -> Start -> Record or simulate -> Finish -> Review -> Reveal rewards -> Updated map and profile`

The first playable includes explicit journey recording, simulated journeys, personal discovery progress, a discovery map, simple XP and achievements, journey results, profile, and one suggested challenge.

Deferred until the core loop is proven:

- Route planning and turn-by-turn navigation
- Automatic background journey detection
- User-facing live vehicle tracking
- Accounts and cloud sync
- Social feeds, leaderboards, and monetary rewards

`PRODUCT_BRIEF.md`, `FIRST_PLAYABLE.md`, this file, Figma, and the Notion tracker are the current sources of truth.

## Explore experience

Explore is the default screen and emotional center of the product. It combines:

- An edge-to-edge map and current location
- Nearby HSL stops and stations
- Clear discovered and undiscovered network styling
- Exploration progress and transport-mode filtering
- A suggested challenge and player level
- A prominent Start journey action
- Primary navigation to journeys and profile

Keep route planning, departure boards, and live vehicles out of the first Explore version.

## Data and maps

- Mapbox renders the basemap and interactive map layers.
- HSL/Digitransit is the authoritative source for transit stops, stations, routes, patterns, and modes.
- Stable remote identifiers should be preserved for discovery history.
- Locations may support multiple transport modes; do not infer mode from a display name.
- API and map credentials must come from local or environment configuration and must never be committed.

## Design direction

The approved direction is a light Material 3 Android interface with warm neutral backgrounds, pale-mint tonal surfaces, deep green primary actions, violet route accents, and amber rewards.

Figma source:

- https://www.figma.com/design/WmgAH1wW6CNvrcdK0tjUse?node-id=25-2

Implementation should use Jetpack Compose, Material 3, edge-to-edge layouts, correct system insets, and accessible touch targets. Translate the Figma design into reusable components and theme tokens rather than literal canvas coordinates.

## Project tracking

Active implementation work is tracked in Notion rather than an in-repository checklist.

- HSLNav Tasks: https://app.notion.com/p/059c5922c2bf4f6f83f7e199c8612a8f

Check the tracker before starting a new feature and keep task status aligned with completed work.

## Architecture

HSLNav is currently a single-module Kotlin and Jetpack Compose Android app. Keep the structure simple while the first playable is still being defined; introduce additional modules only when clear ownership or build boundaries justify them.

```text
:app    Application code, UI, data access, and composition root
```

Existing conventions:

- Immutable `StateFlow` UI state from ViewModels
- Lifecycle-aware state collection in Compose
- Sealed UI states for loading, permission, tracking, and error conditions
- Edge-to-edge enabled at the activity level

Keep networking and persistence outside Composables. Organize code by responsibility inside `:app` before considering new Gradle modules.

## Development workflow

Common verification commands:

```bash
./gradlew test
./gradlew assembleDebug
./gradlew lint
```

Instrumented tests require a connected device or emulator:

```bash
./gradlew connectedAndroidTest
```

For visual changes, compare the running compact-phone layout with Figma and verify success, loading, empty, permission-denied, provider-disabled, and network-error states as applicable.

## Working rules

- Read the product brief and first-playable document before expanding scope.
- Preserve existing user changes; the worktree may already be dirty.
- Never reset or discard unrelated edits.
- Do not commit credentials, local configuration, generated output, or IDE-local files.
- Keep changes modular and add focused tests for behavior changes.
- Preserve simulated journeys until the reward loop can be tested without physical travel.
- Do not introduce deferred product features merely because an API supports them.
- Update this file only when a durable product, architecture, design, or workflow decision changes. Do not use it as a progress log.
