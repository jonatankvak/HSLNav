# Explore feature

Owns Explore presentation and feature-specific UI states. It consumes domain/repository contracts and must not depend directly on networking or Apollo.

- `ExploreAreaFeed`: observes the player location while Explore is shown, resolves each one once, reloads nearby stops as the player moves, and applies the mode filter and the selection. It emits all of that as one `ExploreArea` snapshot.
- `ExploreStops`: the only place that decides the **Discovery** status shown by the Explore Panel and the map, and since when the player has it.
- `ExplorePanel`: the one panel at the bottom. `ExploreUiState` decides what its Now row (`ExploreNowRow`) and its Stops line (`ExploreStopsLine`) say. `ExplorePanelState` holds its height, which only layout code reads, so a drag does not recompose Explore.
- `ExploreNotice`: every message about the player's location or a journey that did not start, with its wording and what the big button does about it. `noticeFor` picks the one that matters most.
- `ExploreTopHud`: the Level & XP Pill, the Territory Pill, and the mode filter. The bar in the Territory Pill fills up to the **Territory Claim**, and its mark is the **Territory Milestone**.
- `ExploreEvent`: everything the player can ask for on Explore. `ExploreScreen` reports it through one `onEvent`, and its nested types say whether `ExploreViewModel` or `ExploreLocationAccess` handles it.
- `ExploreLocationAccess`: the only place that asks for location and notification permission and opens the Settings app.
