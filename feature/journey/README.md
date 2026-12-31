# Journey feature

Owns the Reward Reveal, the journey history in the Journeys tab, and the details of one past Journey. It reads Journeys from `JourneyRepository` and rewards from `ProgressionRepository`; it never calculates progression itself. Live Journeys start and run on Explore.

`JourneyDetailScreen` shows one accepted Journey: its map, Rides, Stops with times, and XP. The map is `JourneyMap` from `:core:maps`. The Reward Reveal draws the same data without a basemap, with `JourneyPathMap`.
