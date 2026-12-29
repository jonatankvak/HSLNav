# Android practices that tools cannot check

Detekt and `MainThreadRule` enforce the rest (see Step 2 of `SKILL.md`). Only call something an
Android best practice when an official page says so, and link that page in the finding. Otherwise
present it as a preference.

## Check

- **One constructor** (project preference). An injected class has a single `@Inject` constructor. Tests pass fakes to it.
  Do not add a second constructor only for tests.
- **No test code in production** (project preference). Production code has nothing that only tests use: no fake or
  no-op implementation, and no default argument that spares tests from passing a dependency. A forgotten
  dependency then fails to compile instead of silently doing nothing. Detekt only catches the class names.
- **Main-safe data layer.** A `suspend` function in a repository or data source can be called from
  the main thread. The class that does the slow work switches the dispatcher, not the caller.
  <https://developer.android.com/kotlin/coroutines/coroutines-best-practices>
- **Work has an owner.** Work ends with the screen (`viewModelScope`), with the app process
  (`@ApplicationScope`), or must survive the process (WorkManager). Ask which one is needed.
  <https://developer.android.com/topic/architecture/data-layer>
- **One DataStore per file.** Use the top-level `preferencesDataStore` delegate. A Hilt singleton is
  not enough, because instrumented tests create a new component in the same process.
  <https://developer.android.com/topic/libraries/architecture/datastore>
- **Broadcast receivers finish quickly.** `goAsync()` allows less than 10 seconds. Longer work has to
  be scheduled; this project uses WorkManager.
  <https://developer.android.com/develop/background-work/background-tasks/broadcasts>
- **State is known before it is used** (project preference). Settings and saved data load in the background, so check what
  happens to events, taps, and crashes before loading ends.

## Do not report

These came up in the audit of December 2026 and are correct as they are:

- `@Immutable` on `ExploreUiState`: its lists are never changed after they are created.
- No `key` for the stops in Journey details: a journey can visit a stop twice, and duplicate keys crash.
- Several `StateFlow`s in `ProfileViewModel`: one per independent part of the screen is allowed.
- The wake lock of up to 12 hours in `OngoingJourneyService`: the vehicle feed disconnects without it.
