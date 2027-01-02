# HelStop

> **Travel around Helsinki. Discover the network. Build a personal map of everywhere you have been.**

**HelStop** is an Android public-transport exploration game for the Helsinki region (**HSL Service Area**). Rather than acting as a route planner or turn-by-turn navigation app, HelStop turns everyday bus, tram, metro, commuter rail, and ferry rides into a personal discovery map—matching live rides to real HSL vehicles, revealing visited **Stops** and **Stations**, advancing **Territory** and **Mode Stop Catalog** progress, and awarding XP, levels, **Achievements**, and **Suggested Challenges**.

---

## Core Loop & Walkthrough

```text
Explore -> Start -> Ride -> Finish -> Verify -> Reveal rewards -> Updated map & profile
```

| Explore | Ongoing Journey | Reward Reveal | Profile | Journey Details |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/explore.png" alt="Explore discovery map" width="180" /> | <img src="docs/screenshots/ongoing-journey.png" alt="Ongoing journey with the expanded Journey Strip" width="180" /> | <img src="docs/screenshots/journey-reveal.png" alt="Journey reward reveal" width="180" /> | <img src="docs/screenshots/profile.png" alt="Profile with Territory cards" width="180" /> | <img src="docs/screenshots/journey-detail.png" alt="Journey details replay map" width="180" /> |

1. **Explore**: Edge-to-edge OpenFreeMap `liberty` daylight map showing Helsinki **Territories** (unclaimed mist veil, gold in-progress, Tram Green claimed), hollow undiscovered stops vs. HSL-colored discovered stops and multi-mode **Stations**, mode filter chips, and the Explore Panel with the **Suggested Challenge** or **Next Achievement**, one-tap **Start journey**, and nearby stops.
2. **Ongoing Journey**: Stays on Explore, with a calm **Journey Strip** above the bottom bar of every tab and a foreground location service (`OngoingJourneyService`). Behind the scenes, HelStop compares device location against HSL's real-time HFP MQTT vehicle feed and Digitransit **Vehicle Trips** to match **Rides**, asking a single clear **Vehicle Question** only when two vehicles could change which **Transit Locations** count ([ADR-0004](docs/adr/0004-ride-based-journeys.md)).
3. **Reward Reveal**: In-place, choreographed, tap-to-skip **Reward Panel** on Explore (`DESIGN.md` §6.1 & §7.3) fitting the revealed path on the map with gold-glowing new stops and stop labels, lighting up explored/claimed **Territories**, counting up the top HUD pills, and listing Territory milestones/claims, **Achievements**, completed **Challenges**, and rides that didn't count.
4. **Profile**: Purely derived **Progression** summary ([ADR-0002](docs/adr/0002-stops-only-v1-domain-model.md)): level and XP, a card with its own drawing for every **Territory**, the other **Achievements**, and each **Mode Stop Catalog** (Metro, Tram, Commuter Rail, Ferry). Below them are the switch for crash and problem reports, map and data credits, and a confirmed reset of all progress.
5. **Journey History & Details**: Log of immutable accepted **Journeys** by month, each with its route badge, what it found, and its XP. Opening one fits its path to an interactive basemap, with each **Ride** in its mode color and new stops in gold, above its rewards and a line of its rides and stops with times.

---

## Architecture & Module Boundaries

HelStop is organized into 12 production Gradle modules plus `:core:testing`, with strict compile-time dependency boundaries verified by `./gradlew verifyModuleBoundaries`.

### Architecture & Runtime Walkthrough (Video)

https://github.com/user-attachments/assets/89640af8-da63-4c65-b4e5-2948cd0ef289

<details>
<summary>Video chapters (7:06)</summary>

- **0:00** — The Big Picture & Core Gameplay Loop
- **0:47** — 13-Module Layered Architecture
- **1:45** — Enforced Dependencies & Single-Owner SDK Isolation
- **2:31** — Frameworks, Libraries & External APIs
- **3:35** — Flow #1: Exploring the Map & 4-Tier Caching
- **4:26** — Flow #2: Live Journeys & Ride Matching
- **5:23** — Flow #3: Derived Progression & Privacy Gate
- **6:22** — Quick Mental Map

</details>

```mermaid
flowchart TD
    app[":app<br/>Composition root, Navigation,<br/>Foreground Service, PostHog"]

    explore[":feature:explore<br/>Explore map, Explore Panel & Reward Panel"]
    journey[":feature:journey<br/>Journey History & Details"]
    profile[":feature:profile<br/>Explorer Passport & Diagnostics UI"]

    data[":core:data<br/>Repositories, Ride Matching,<br/>Progression Engine, Bundled Assets"]
    maps[":core:maps<br/>MapLibre Compose & Map Overlays"]
    design[":core:designsystem<br/>Helsinki Street Tactile Theme & UI"]

    network[":core:network<br/>Apollo GraphQL & HFP MQTT Feed"]
    database[":core:database<br/>Room Durable Store & API Cache"]
    location[":core:location<br/>Fused Location Client"]

    model[":core:model<br/>Platform-independent Domain Models"]
    common[":core:common<br/>Scopes, Dispatchers & Diagnostics"]

    app --> explore & journey & profile
    app --> data & maps & design & network & database & location & model & common

    explore --> data & maps & design & location & model & common
    journey --> data & maps & design & model & common
    profile --> data & design & model & common

    data --> network & database & location & model & common
    maps --> design & model
    design --> model
    network --> model & common
    location --> model & common
```

### Module Responsibilities & Enforced Guardrails

| Module | Ownership | Encapsulation Boundary |
|---|---|---|
| `:app` | `MainActivity`, Hilt component root, Navigation Compose shell, Journey Strip, `OngoingJourneyService`, WorkManager verification, `PostHog` sink, debug-only `FakeRideReceiver` | Only module allowed to depend on `com.posthog` |
| `:feature:explore` | Explore discovery map, Explore Panel, Reward Panel, mode filters, live path of the Ongoing Journey | No `:feature:* -> :feature:*` edges; no `:core:network` or `:core:database` classpath leaks |
| `:feature:journey` | Journey History and Journey Details | Same feature boundary guarantees |
| `:feature:profile` | Level & XP, Territory cards, Achievements, stops by mode, attribution, consent UI | Pure Compose UI without map dependency |
| `:core:designsystem` | **Helsinki Street Tactile** palette, Space Grotesk & Plus Jakarta Sans typography, tactile controls, Transport Mode labels, pills & badges, motion & haptics | Depends only on `:core:model`; guarded by `DesignTokenGuardrailTest` & `HelStopColorContractTest` |
| `:core:maps` | MapLibre Compose `TransitMap`, `JourneyMap`, reward map overlays, GeoJSON builders & layer styling | Only module allowed to depend on `org.maplibre` |
| `:core:data` | Repositories, ride matching & verification, `ProgressionEngine`, spatial-bucket caching & fallback ladders, bundled Helsinki assets | Owns all TTLs, Room cache policies, and offline fallback ([ADR-0003](docs/adr/0003-caching-and-storage-architecture.md)) |
| `:core:network` | Digitransit GraphQL queries (Apollo) and HSL High-Frequency Positioning (MQTT) | Stateless transport that returns `:core:model` types; only module allowed to depend on `Apollo` & `Paho MQTT` |
| `:core:database` | Room durable tables (`Journeys`, `OngoingJourney`) and disposable TTL-managed API cache tables | Only module allowed to depend on `androidx.room` |
| `:core:location` | Device location flow & permission checks | Only module allowed to depend on `com.google.android.gms` |
| `:core:model` | Pure JVM domain models (`Journey`, `TransitLocation`, `Ride`, `PlayerProgression`, etc.) | Zero Android or project dependencies |
| `:core:common` | `@ApplicationScope`, `@IoDispatcher`, `@DefaultDispatcher`, `Diagnostics` contract | Shared coroutine & diagnostic primitives |
| `:core:testing` | Test-only fakes and Helsinki coordinate/progression fixtures | Strictly forbidden from all production configurations |

---

## Tech Stack & Engineering Highlights

- **Language & Build**: Kotlin `2.4`, Android Gradle Plugin `9.4`, Gradle Convention Plugins (`build-logic/`), Version Catalog (`gradle/libs.versions.toml`), `minSdk 30` / `targetSdk 37` / `compileSdk 37`.
- **UI & Design System**: Jetpack Compose + Material 3, Navigation Compose (type-safe routes), edge-to-edge layouts with status bar protection, Android Reduced Motion compliance, `>= 48dp` touch targets, and automated WCAG 2.1 contrast & raw-color lint tests (`HelStopColorContractTest`, `DesignTokenGuardrailTest`).
- **Maps & Transit Data**: MapLibre Compose (`OpenFreeMap liberty` vector tiles), Digitransit Routing GraphQL API via Apollo Kotlin 5, and HSL live vehicle positions via Eclipse Paho MQTT.
- **Persistence & Background Work**: Room (separated durable user store vs. disposable API cache with spatial bucketing), DataStore Preferences, Hilt DI, Foreground Location Service, and WorkManager for deferred offline ride verification.
- **Code Quality**: `ktlint` (`.editorconfig`), `detekt` with type resolution + `compose-rules` + `config/detekt/android-practices.yml`, Android Lint, and GitHub Actions CI ([ADR-0001](docs/adr/0001-ci-cd-verification-and-release-pipeline.md)).
- **Privacy by Design**: Location history and accepted journeys stay on-device; optional crash/problem diagnostics are strictly opt-in with equal-prominence consent choices, redacted payloads, and zero SDK initialization when unconfigured ([ADR-0006](docs/adr/0006-diagnostics-with-consent.md), [diagnostics record](docs/privacy/diagnostics.md)).

---

## Quick Start (Zero-Config Clone & Run)

No API keys, signing keystores, or external accounts are required to build, test, or run HelStop.

### Prerequisites

- **JDK 17**
- **Android SDK** with platform **API 37** (Android Studio or `sdkmanager`)

### Clone, Build & Run

```bash
git clone https://github.com/jonatankvak/HelStop.git
cd HelStop

# Build the debug APK (zero secrets required)
./gradlew assembleDebug

# Install onto a connected Android device or emulator (API 30+)
./gradlew :app:installDebug
```

Out of the box without any secrets:

- The app launches into **City Preview** centered on Helsinki using **OpenFreeMap** vector tiles and the bundled offline HSL stop & mode-catalog fallback (`helsinki_offline_stops.json`, `offline_mode_catalogs.json`).
- Diagnostics remain completely disabled and no consent prompt is shown ([ADR-0006](docs/adr/0006-diagnostics-with-consent.md)).
- All unit tests, lint checks, static analysis, module boundary checks, debug builds, and unsigned release builds pass cleanly.

### Optional: Live Digitransit Data & Debug Fake Rides

To query live Digitransit stops, mode stop catalogs, and vehicle trips (and to test live rides without travelling to Helsinki), add a free [Digitransit subscription key](https://digitransit.fi/en/developers/) to your git-ignored `local.properties` or environment:

```properties
# local.properties (git-ignored)
DIGITRANSIT_API_KEY=your_digitransit_subscription_key
```

Debug builds include a fake-ride broadcast tool (`FakeRideReceiver`) that attaches your emulator to a real HSL tram, metro, bus, train, or ferry currently running in Helsinki so you can experience the entire live loop end-to-end. See [`app/README.md`](app/README.md) for commands and examples.

---

## Verification & Test Suite

Run the full local verification suite matching GitHub Actions CI:

```bash
# Module boundaries, ktlint, detekt (with type resolution), unit tests, Android Lint, debug & unsigned release APKs
./gradlew verifyLocal
```

Individual checks:

```bash
./gradlew verifyModuleBoundaries   # Enforce Gradle dependency graph & library ownership
./gradlew ktlintCheck              # Kotlin formatting check (ktlintFormat to auto-fix)
./gradlew detekt                   # Static analysis, Compose rules & Android practices
./gradlew test                     # JVM unit tests across all modules
./gradlew lint                     # Android Lint across all Android modules
./gradlew assembleDebug            # Debug APK
./gradlew :app:assembleRelease     # Minified & resource-shrunk release APK (unsigned without signing secrets)
```

Instrumented Compose UI & Hilt integration tests (requires a booted emulator or connected device):

```bash
./gradlew connectedDebugAndroidTest
```

---

## Documentation, ADRs & Domain Glossary

| Document | Description |
|---|---|
| [`PRODUCT_BRIEF.md`](PRODUCT_BRIEF.md) | Product vision, pillars, and long-term exploration direction |
| [`FIRST_PLAYABLE.md`](FIRST_PLAYABLE.md) | First Playable scope, progression rules, XP table, territories, achievements, and challenges |
| [`DESIGN.md`](DESIGN.md) | **Helsinki Street Tactile** color contract, typography, cartography, motion, and screen blueprints (Penpot: [Explore](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=48990264-9594-81a5-8009-2ed390077c74&page-id=51be3c51-43df-80c3-8009-217dd550f3ba), [Journey](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=af0d4999-2a12-80e9-8009-2ed390a50478&page-id=af0d4999-2a12-80e9-8009-2ed390a50479), [Profile](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=48990264-9594-81a5-8009-2ed390b98fa9&page-id=48990264-9594-81a5-8009-2ed390b98faa), [components](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=f432ccc7-88a4-805f-8009-217dea1b9118&page-id=51be3c51-43df-80c3-8009-217dd550f3ba)) |
| [`GLOSSARY.md`](GLOSSARY.md) | Canonical domain terminology used across code, tests, and docs |
| [`ADR-0001`](docs/adr/0001-ci-cd-verification-and-release-pipeline.md) | CI/CD verification and release pipeline |
| [`ADR-0002`](docs/adr/0002-stops-only-v1-domain-model.md) | Stops-only v1 domain model & derived progression |
| [`ADR-0003`](docs/adr/0003-caching-and-storage-architecture.md) | Four-tier caching, spatial bucketing, and storage architecture |
| [`ADR-0004`](docs/adr/0004-ride-based-journeys.md) | Ride-based live journeys & HSL vehicle matching |
| [`ADR-0006`](docs/adr/0006-diagnostics-with-consent.md) | Consent-gated diagnostics & privacy boundaries ([record of processing](docs/privacy/diagnostics.md)) |
| [`app/README.md`](app/README.md) | Ongoing Journey runtime architecture & debug fake-ride walkthrough |

---

## Data & Map Credits

- Live transit data © **Digitransit** and bundled offline GTFS snapshot © **HSL** (Helsinki Region Transport), licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) ([Digitransit Terms of Use](https://digitransit.fi/en/developers/apis/7-terms-of-use/)).
- Vector basemap tiles by [OpenFreeMap](https://openfreemap.org), © [OpenMapTiles](https://www.openmaptiles.org/), and © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) (ODbL). Rendered with [MapLibre](https://maplibre.org/).
