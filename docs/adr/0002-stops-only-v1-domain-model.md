---
status: accepted
---

# Stops-only v1 domain model

> [ADR-0004](0004-ride-based-journeys.md) changes how live **Journeys** are recorded and accepted, and saves the route used on each **Ride**. The **Progression** rules below still apply.

First Playable **Progression** is built from **Transit Locations** (**Stops** and **Stations**), **Territories**, and **Mode Stop Catalogs** only. Routes, route segments, per-leg routes, and XP for using a **Transport Mode** for the first time are deferred. Accepted **Journeys** are immutable: players cannot edit or delete an individual **Journey**, and the only removal is a full progress reset. **Discoveries**, XP, levels, and **Achievements** are always derived from the stored **Journeys** and are never saved separately.

Earlier product documents promised route and segment discovery, but an accepted **Journey** stores only its visited **Stops** and a recorded path. It does not record which route the player rode or where one leg ended and the next began. Stops alone are enough to test the First Playable question: whether revealing the network makes the player want another **Journey**. These documents also implied that **Discoveries** outlive deleted **Journeys**, which would need a second, separately stored source of truth. Both decisions were made in `JON-35` on 2026-12-22.

## Domain rules

`ProgressionEngine` in `:core:data` and `Progression.kt` in `:core:model` implement these rules. `FIRST_PLAYABLE.md` lists the current XP values, **Achievements**, **Suggested Challenges**, and **Territory** thresholds.

| Concept | v1 rule |
|---|---|
| **Discovery** | Created the first time a **Transit Location** appears in an accepted **Journey**. **Station Grouping** applies, so several platforms of one **Station** count once. |
| **Territory** progress | Each **Discovery** counts toward the one **Territory** whose boundary contains it. A **Discovery** outside every **Territory** still earns XP. |
| **Mode Stop Catalog** progress | The number of a **Tracked Mode**'s catalog locations that are discovered. It is a progress measure only and awards no XP or **Achievements**. Bus has no catalog. |
| XP | The sum of discovery XP, repeat-**Journey** XP, unlocked **Achievements**, and completed **Suggested Challenges**. |
| Level | Calculated from total XP. |
| **Journey** | Immutable once accepted. Any check or correction happens before acceptance: ADR-0004 covers live **Journeys**, and **Simulated Journeys** use a review step. |
| Reset | Removes all accepted **Journeys** at once, which returns every derived value to its starting state. |

## Considered Options

- **Stops only vs. including routes and segments in v1**: Routes and segments would make a richer map, but they need leg detection, route matching, and stored route data before the core loop has been tested.
- **Awarding mode-unlock XP now vs. deferring it**: A visited **Stop** lists every **Transport Mode** that serves it, not the one the player used. At a multi-mode **Station**, awarding mode XP from that list would reward modes the player never rode.
- **Immutable Journeys vs. deleting individual Journeys**: Deletion would either take back **Discoveries**, XP, and **Achievements** the player had already been shown, or require storing them apart from the **Journeys** that earned them. A full reset avoids both.

## Consequences

- Stored **Journeys** remain the only durable progress data, as described in ADR-0003. The same **Journeys**, **Territories**, and **Mode Stop Catalogs** always produce the same **Progression**.
- Changing XP values, **Achievement** rules, or bundled **Territory** definitions in an app update recalculates existing players' XP, levels, and **Achievements**. Such changes need the same care as a data migration.
- A refreshed **Mode Stop Catalog** can change mode completion progress, but not XP, levels, or **Achievements**.
- A player who accepts a wrong **Journey** cannot remove only that one, so the checks before acceptance matter.
- Journey Results and Profile must not show route, segment, or first-time-mode rewards. The recorded path can still be drawn, but it is not a discovered route.

## Deferred

- Discovery of routes and route segments, and any map layer or count based on them
- XP for a first route, segment, or **Transport Mode**
- **Achievements** that depend on routes or on the modes actually ridden
- Editing or deleting an individual accepted **Journey**

Adding routes and segments later would involve:

1. Identifying each leg's route, pattern, and **Transport Mode** during recording and simulation, with a way for the player to correct uncertain matches before acceptance.
2. Adding legs with stable HSL identifiers to the **Journey** model and to the **Durable Store**, with a Room migration that preserves existing **Journeys**.
3. Fetching and caching route and pattern data under the ADR-0003 rules, and defining a segment's identity, including direction and pattern changes.
4. Extending `ProgressionEngine` with route, segment, and mode rules, then updating the reward summary, map, Journey Results, and Profile.
5. Deciding how to treat **Journeys** recorded before the change. They have no leg data, so they would earn no route or segment progress unless it were inferred from their **Stops** and path.
