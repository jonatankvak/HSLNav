# Explore feature

Owns Explore presentation and feature-specific UI states. It consumes domain/repository contracts and must not depend directly on networking or Apollo.

- `ExploreAreaFeed`: observes the player location while Explore is shown, resolves each one once, reloads nearby stops as the player moves, and applies **Station Grouping**, the mode filter, and the selection. It emits all of that as one `ExploreArea` snapshot.
- `ExploreStops`: the only place that decides the **Discovery** status shown by the Nearby sheet, the selected stop, and the map.
- `ExploreEvent`: everything the player can ask for on Explore. `ExploreScreen` reports it through one `onEvent`, and its nested types say whether `ExploreViewModel` or `ExploreLocationAccess` handles it.
- `ExploreLocationAccess`: the only place that asks for location and notification permission and opens the Settings app.
