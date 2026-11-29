---
status: accepted
---

# CI/CD verification and release pipeline

HSLNav uses GitHub Actions on `ubuntu-latest` (hardened for planned public visibility with SHA-pinned Actions, least-privilege `GITHUB_TOKEN`, and Dependabot for `github-actions`) to keep PR feedback fast while gating releases on full emulator verification. PRs run a lightweight `pr-metadata` check (enforcing branch naming `jon-<id>-<short-description>` and PR titles `JON-<id> - <short description>`, exempting `dependabot/*` and `release/*` version-bump PRs) plus two parallel, secret-free jobs — a compile-free `fast-checks` job (`verifyModuleBoundaries`, `ktlintCheck`, and `app/version.properties` guardrails) alongside a consolidated `verify-android` job (`detekt`, `test`, `lint`, `assembleDebug` with `--continue`) — while `connectedDebugAndroidTest` runs on `main` pushes and manual dispatch via `reactivecircus/android-emulator-runner`.

Releases are driven by squash-only merges to `main`: a dedicated PR touching only `app/version.properties` bumps `VERSION_CODE` (and optionally `VERSION_NAME`, which always requires bumping `VERSION_CODE`). Normal feature merges to `main` run both JVM checks (`fast-checks` + `verify-android`) and `connectedDebugAndroidTest` on the Android emulator; version-bump merges skip emulator UI tests (since no app code changed) and, once JVM checks pass, invoke the reusable `.github/workflows/release.yml` workflow (also triggerable via manual `v*` tag pushes) to inject `DIGITRANSIT_API_KEY` and release keystore secrets, build a signed release APK with `android:versionName` set to `<VERSION_NAME>-<VERSION_CODE>-<shortSha>`, create and push tag `v<VERSION_NAME>-<VERSION_CODE>`, and publish a live GitHub Release.

## Considered Options

- **Emulator tests on every PR vs. `main`-only**: Gating every PR on an Android emulator slows iteration and burns runner time unnecessarily; keeping PRs JVM-only while gating auto-releases on `main` emulator tests preserves fast PR feedback without shipping unverified APKs.
- **Gradle Managed Devices vs. `reactivecircus/android-emulator-runner`**: Chose `android-emulator-runner` on a single recent stable `x86_64` API level for proven Linux KVM AVD snapshot caching and explicit `logcat` capture on AGP `9.4.0`.
- **Separate CI job per check vs. consolidated compile job**: Running `detekt`, `test`, `lint`, and `assembleDebug` in one job with `--continue` avoids duplicating KSP, Apollo, and Kotlin compilation across multiple runners while still reporting all failures in one pass.
- **CI-derived versioning vs. committed `app/version.properties`**: Committed `app/version.properties` makes release commits explicit and auditable; using `v<VERSION_NAME>-<VERSION_CODE>` tags allows independent `VERSION_CODE` bumps without tag collisions.
- **Play Store / Firebase App Distribution vs. GitHub Releases**: Deferred store and beta channels until external playtesting begins after First Playable.

## Consequences

- `debug` adds `applicationIdSuffix = ".debug"` so local Android Studio builds and signed GitHub Release APKs coexist on the same device without signature conflicts wiping the Room discovery database.
- `ktlint` (`ktlint-gradle` + root `.editorconfig`) and `detekt` (with `compose-rules`) are wired through a shared `build-logic` convention plugin covering all modules and `build-logic` Kotlin sources (excluding `*.gradle.kts`), adopting strict `ktlint` via one upfront formatting commit and a `detekt` baseline blocking all new findings.
- `isMinifyEnabled = false` stays on `release` for First Playable; R8/ProGuard hardening and `mapping.txt` publication are tracked as a follow-up after the initial CI/CD rollout.
- Git history must be audited for stray secrets before flipping repository visibility to public and enabling GitHub branch protection rulesets on `main` (including push-time branch-name regex enforcement for `jon-<id>-<short-description>`, `release/*`, and `dependabot/*`).
- Because `main` enforces squash-only merges, checking PR titles in CI guarantees every squash commit on `main` carries its Linear issue ID (or release version) without re-running Gradle builds when a PR title is edited.
