# Core testing

Owns reusable test doubles and Helsinki domain fixtures shared across unit and instrumented tests in `:feature:*` modules and `:core:data`.

`:core:testing` is strictly a test-only dependency (`testImplementation` / `androidTestImplementation`) and is blocked from production compile classpaths by `./gradlew verifyModuleBoundaries`.

## Package layout

- `fakes/`: In-memory repository fakes (`FakeJourneyRepository`, `FakeProgressionRepository`, `FakeModeStopCatalogRepository`, `FakeNearbyTransitRepository`, `FakeTerritoryRepository`, `FakeLocationRepository`) and `FakeClock`.
- `fixtures/`: Sample Helsinki builders for `TransitLocation`, `NearbyTransitItem`, `Ride`, `OngoingJourney`, `JourneyVisitedStop`, `ModeStopCatalog`, `Territory`, `Journey`, and `PlayerProgression` following canonical `GLOSSARY.md` terminology.
