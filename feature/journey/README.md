# Journey feature

Owns the Start journey picker, simulated playback, Journey Review, Reward Reveal, the journey history in the Journeys tab, and the details of one past Journey. It saves accepted Journeys through `JourneyRepository` and reads rewards from `ProgressionRepository`; it never calculates progression itself.

`JourneyViewModel` covers playback and review. Its journey ID, playback point, and deselected stops live in `SavedStateHandle`, so after process death playback continues from the last saved point and review keeps the player's choices. The fixed ID also means a restored screen can never save the same Journey twice.

`JourneyDetailScreen` shows one accepted Journey: its map, Rides, Stops with times, and XP. The map is `JourneyMap` from `:core:maps`, which is why this module depends on it.
