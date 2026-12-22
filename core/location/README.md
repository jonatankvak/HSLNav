# Core location

Owns the device location stream shared by Explore and live **Journey** recording. Google Play Services types stay `internal` and never leak outside `:core:location`.

## Package layout

- Root: public `LocationRepository` contract and sealed `LocationState`.
- `internal/`: state derivation (`DefaultLocationRepository`) and the Android and Play Services seams (`LocationAccessMonitor`, `LocationClient`).
- `di/`: Hilt bindings (`LocationModule`).

## Consumer contract

- Location updates run only while `observeLocation()` is collected. Each collector owns its own request.
- Android does not broadcast permission changes. Call `refresh()` after a permission result and whenever the screen resumes.
- The module declares the permissions it needs but never requests them. The feature owns the request UI.
