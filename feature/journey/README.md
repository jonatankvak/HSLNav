# Journey feature

Owns the Reward Reveal, the journey history in the Journeys tab, and the details of one past Journey. It reads Journeys and their rewards from `ProgressionRepository`; it never calculates progression itself. Live Journeys start and run on Explore.

`JourneyHistoryScreen` lists the journeys by month, each with its route badge, what it found, and its XP. `JourneyDetailScreen` shows one of them: its map, one line for each reward, and its Rides and Stops as one line. Both follow `DESIGN.md` §7.5. `JourneyRewardLine.kt` puts rewards into words for both screens, and the XP of its lines always adds up to the XP of the journey.

The map is `JourneyMap` from `:core:maps`. The Reward Reveal draws the same data without a basemap, with `JourneyPathMap`.
