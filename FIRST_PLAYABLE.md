# HSLNav First Playable

## Purpose

The first playable should answer one question:

> Does completing a real or simulated public-transport journey and revealing new parts of the network feel rewarding enough to make the player want another journey?

It is a product prototype, not a complete transit application.

## Core loop

1. Open the exploration map.
2. Start a journey.
3. Travel or run a simulated journey.
4. Finish the journey.
5. Reveal newly discovered stops and stations, and update Territory and Mode Stop Catalog progress.
6. Award XP, unlock achievements, and complete any suggested challenges.
7. Suggest one understandable challenge for a future journey.

## Primary screens

### Explore

The default screen and emotional center of the product.

It shows:

- The Helsinki-region transit network.
- Discovered stops and stations in color, with Territory progress.
- Undiscovered stops and stations in a quiet, subdued style.
- Current player level and progress.
- One suggested challenge.
- A prominent **Start journey** action.

The map should make progress visible without requiring the player to read statistics.

### Journey in progress

A deliberately simple recording state.

It shows:

- That recording is active.
- Elapsed time.
- Recently recognized stop, when available.
- A clear **Finish journey** action.

It does not provide turn-by-turn directions.

### Journey results

The reward moment after finishing a journey.

It reveals rewards in this order:

1. Journey path.
2. Newly discovered stops and stations.
3. Territory progress, including any Milestone or Claim reached.
4. XP earned and level progress.
5. Achievement unlocks and completed challenges.
6. A suggested next challenge.

The reveal should feel celebratory but remain quick and skippable.

### Profile

A summary of long-term progress.

It shows:

- Player level and total XP.
- Unique stops and stations discovered.
- Territory and Mode Stop Catalog progress.
- Achievement collection.
- A confirmed action to reset all progress.

### Journeys

The history of accepted journeys, newest first, and a way to start another one.

## Initial progression rules

Progression uses stops and stations, Territories, and Mode Stop Catalogs only. Routes, route segments, and XP for first-time transport modes are deferred; see [ADR-0002](docs/adr/0002-stops-only-v1-domain-model.md).

Exact values will be tuned after trying the prototype.

| Event | Initial reward |
|---|---:|
| Discover a stop or station | 10 XP |
| Complete a journey with no new discoveries | 5 XP |
| Unlock a Bronze achievement | 25 XP |
| Unlock a Silver achievement | 50 XP |
| Unlock a Gold achievement | 100 XP |
| Complete a suggested challenge | 20–75 XP, listed below |

Rewards should favor breadth of exploration over repeatedly farming one commute.

Players start at level 1. Reaching level 2 takes 50 XP, and each later level takes 25 XP more than the one before it (75 XP for level 3, 100 XP for level 4, and so on).

### Territories

Each Territory has a Milestone and a higher Claim threshold, counted in discovered stops and stations.

| Territory | Milestone | Claim |
|---|---:|---:|
| Central Helsinki | 3 | 8 |
| Suomenlinna & Islands | 1 | 3 |
| Kallio & Sörnäinen | 2 | 5 |
| Pasila & Vallila | 2 | 5 |
| West Helsinki | 2 | 6 |
| East Helsinki | 3 | 7 |
| Espoo & Tapiola | 3 | 7 |
| Vantaa | 2 | 6 |

### Mode Stop Catalogs

Metro, Commuter Rail, Tram, and Ferry each show how many of their stops and stations have been discovered. This progress awards no XP or achievements. Bus stops can be discovered, but Bus has no catalog.

## Starter achievements

The first playable uses a small set whose progress is easy to understand.

| Achievement | Requirement | Tier |
|---|---|---|
| First Ride | Complete the first journey | Bronze |
| Getting Around | Discover 10 unique stops or stations | Silver |
| Across Helsinki | Discover stops or stations in 3 different Territories | Silver |
| Network Explorer | Discover 25 unique stops or stations | Gold |
| Explore *Territory* (one per Territory) | Reach the Territory Milestone | Bronze |
| Claim *Territory* (one per Territory) | Reach the Territory Claim | Gold |

## Suggested challenges

The player sees the first unfinished challenge in this list. A later challenge can be completed early and still awards its XP.

| Order | Challenge | Requirement | Reward |
|---:|---|---|---:|
| 1 | Take your first journey | Complete 1 journey | 20 XP |
| 2 | Discover 3 transit locations | Discover 3 unique stops or stations | 25 XP |
| 3 | Reach a territory milestone | Reach the Milestone in any Territory | 35 XP |
| 4 | Explore a second territory | Discover stops or stations in 2 Territories | 35 XP |
| 5 | Discover 8 transit locations | Discover 8 unique stops or stations | 40 XP |
| 6 | Venture across 4 territories | Discover stops or stations in 4 Territories | 50 XP |
| 7 | Claim a Helsinki territory | Reach the Claim threshold in any Territory | 75 XP |

After all seven are complete, no challenge is suggested.

## Journey capture

The first playable uses explicit **Start journey** and **Finish journey** controls.

During development, it must also support simulated journeys. This allows the reward loop and map reveal to be tested repeatedly without physically traveling for every iteration.

Automatic background journey detection is deferred until the core experience proves enjoyable.

## Discovery rules

For the first playable:

- A stop is discovered when it is part of an accepted completed journey.
- Stops that belong to the same station count as one discovery.
- A discovery counts toward the Territory that contains it. A stop or station outside every Territory can still be discovered and earns XP.
- A discovery counts toward the Mode Stop Catalog of every tracked mode that lists it.
- Accepted journeys cannot be edited or deleted individually. The only removal is a full progress reset, which clears all journeys.
- Discoveries, XP, levels, and achievements are derived from the stored journeys, so a full reset clears them too.

The player should review detected journey details before accepting rewards when detection is uncertain.

## Prototype boundaries

Included:

- Manual journey recording state.
- Simulated journey data.
- Personal discovery state.
- Map progress visualization.
- Journey results and reward reveal.
- XP, levels, starter achievements, and suggested challenges.
- A basic profile and journey history.

Not included:

- Route, route segment, or per-leg route discovery.
- XP for using a transport mode for the first time.
- Editing or deleting individual accepted journeys.
- Route planning or navigation.
- Automatic background journey detection.
- Real-time vehicle positions.
- Friends, leaderboards, or social feeds.
- Accounts or cloud sync.
- Monetary rewards.
- A complete achievement catalog.

## Evaluation

After using the first playable, we should be able to answer:

- Is the discovered-network map immediately understandable?
- Does the journey result feel rewarding?
- Which reward creates the most curiosity: stops, Territories, mode progress, XP, or achievements?
- Does the suggested challenge create a believable reason to explore?
- Is manual journey recording acceptable at this stage?
- Does the player want to complete another journey?

## Completion criteria

The first playable is successful when a test journey can move through the entire core loop and update persistent player progress:

`Explore -> Start -> Record or simulate -> Finish -> Review -> Reveal rewards -> Updated map and profile`

Visual polish matters at the reveal moment, but production-grade journey detection does not.
