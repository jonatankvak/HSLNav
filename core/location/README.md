# Core location

Owns the device location stream shared by Explore and live **Journey** recording. Google Play Services types stay `internal` and never leak outside `:core:location`.

## Package layout

- Root: public `LocationRepository` contract and sealed `LocationState`.
- `internal/`: state derivation (`DefaultLocationRepository`) and the Android and Play Services seams (`LocationAccessChecker`, `LocationClient`).
- `di/`: Hilt bindings (`LocationModule`, and `LocationClientModule` for each build type).
- `src/debug`: `FakeLocationOverride`, which replaces the device location for the fake-ride tool in `:app`. Release builds do not contain it.

## Consumer contract

- `:core:data` collects the stream for the **Ongoing Journey**.
- Location updates run only while `observeLocation()` is collected. Each collector owns its own request.
- Permission and location-setting changes are not observed. Call `refresh()` after a permission result and whenever the screen resumes. A Quick Settings location toggle made while the app stays open is picked up on the next refresh.
- The module declares the permissions it needs but never requests them. The feature owns the request UI.
