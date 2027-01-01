# HelStop First Playable

## Purpose

The first playable should answer one question:

> Does completing a real public-transport journey and revealing new parts of the network feel rewarding enough to make the player want another journey?

It is a product prototype, not a complete transit application.

## Core loop

1. Open the exploration map.
2. Start a journey.
3. Ride any HSL vehicles.
4. Finish the journey, or let it end by itself.
5. Reveal newly discovered stops and stations, and update Territory and Mode Stop Catalog progress.
6. Award XP, unlock achievements, and complete any challenges.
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

### Ongoing journey

Explore shows the ongoing journey after **Start journey**. There is no picker and no separate screen, and the phone can stay in a pocket. The same strip above the bottom bar is on Journeys and Profile too.

It shows:

- That the journey is live, and the elapsed time.
- The current state, such as "Looking for your ride" or the next stop.
- Stops lighting up on the map as they are passed. XP waits for the results.
- A question when two vehicles are possible, such as "Which tram are you on?".
- A clear **Finish journey** action.

A notification shows the same state while the app is in the background. Explore does not show turn-by-turn directions, departure times, or live vehicles during a journey.

### Journey results

The reward moment after finishing a journey. It is shown on the Explore map. If rides still need checking, it waits until they are done.

It reveals rewards in this order:

1. Journey path.
2. Newly discovered stops and stations.
3. Territory progress, including any Milestone or Claim reached.
4. XP earned and level progress.
5. Achievement unlocks and completed challenges.
6. After **Done**, a suggested next challenge, or the next achievement once all challenges are complete.

The reveal should feel celebratory but remain quick and skippable.

### Profile

A summary of long-term progress.

It shows:

- Player level and total XP.
- Unique stops and stations discovered.
- A card for each Territory, which opens the stops found there and the journeys that found them.
- Mode Stop Catalog progress.
- Achievements that are not about a Territory.
- Crash and problem reports, map and data credits.
- A confirmed action to reset all progress.

### Journeys

The history of accepted journeys, newest first. New journeys start on Explore. Each one says what the player rode and what they found. Opening a journey shows its path on a map, its rides and stops with times, which stops were new, and what the XP was for. Explore does not draw past journeys.

## Initial progression rules

Progression uses stops and stations, Territories, and Mode Stop Catalogs only. Rewards for routes, route segments, and first-time transport modes are deferred; see [ADR-0002](docs/adr/0002-stops-only-v1-domain-model.md).

Exact values will be tuned after trying the prototype.

| Event | Initial reward |
|---|---:|
| Discover a stop or station | 10 XP |
| Complete a journey with no new discoveries | 5 XP |
| Unlock a Bronze achievement | 25 XP |
| Unlock a Silver achievement | 50 XP |
| Unlock a Gold achievement | 100 XP |
| Complete a challenge | 20–75 XP, listed below |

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

## Challenges

The suggested challenge is the first unfinished one in this list. A later challenge can be completed early and still awards its XP.

| Order | Challenge | Requirement | Reward |
|---:|---|---|---:|
| 1 | Take your first journey | Complete 1 journey | 20 XP |
| 2 | Discover 3 transit locations | Discover 3 unique stops or stations | 25 XP |
| 3 | Reach a territory milestone | Reach the Milestone in any Territory | 35 XP |
| 4 | Reach a second territory | Discover stops or stations in 2 Territories | 35 XP |
| 5 | Discover 8 transit locations | Discover 8 unique stops or stations | 40 XP |
| 6 | Venture across 4 territories | Discover stops or stations in 4 Territories | 50 XP |
| 7 | Claim a Helsinki territory | Reach the Claim threshold in any Territory | 75 XP |

After all seven are complete, the next achievement takes the place of the suggested challenge. It is the locked achievement that needs the fewest further stops or stations. If several need the same number, the one with the highest tier comes first, then the first one in the list of starter achievements, with Territories in the order above. After every achievement is unlocked, nothing is suggested.

## Journey capture

The player taps **Start journey** once and travels. The app works out which vehicles they ride by comparing their location with HSL's live vehicle positions; see [ADR-0004](docs/adr/0004-ride-based-journeys.md).

- A journey can contain many rides. Changing vehicles continues the same journey.
- A ride counts when the player was at a stop with the vehicle, moved with it, and left it at or near a later stop. ADR-0004 lists the exceptions for late starts and underground Metro.
- The journey ends when the player taps **Finish journey**, or about 15 minutes after the last ride.
- Verified rides are accepted automatically. Rides that cannot be verified are dropped with a reason, and a journey with no verified rides is not saved.
- A ride needs a live match at some point. Parts travelled offline are checked once the phone is online, for up to 24 hours.
- Each ride saves its mode, route, direction, boarding stop, and exit stop for future use. No reward uses them yet.

Debug builds can put the player on a real HSL vehicle with a fake location, so the whole loop can be tested without travelling; see [the app module](app/README.md).

Detecting a journey without tapping Start is deferred until the core experience proves enjoyable.

## Discovery rules

For the first playable:

- A stop is discovered when it is part of an accepted completed journey. A verified ride includes every stop from boarding to exit.
- Stops that belong to the same station count as one discovery.
- A discovery counts toward the Territory that contains it. A stop or station outside every Territory can still be discovered and earns XP.
- A discovery counts toward the Mode Stop Catalog of every tracked mode that lists it.
- Accepted journeys cannot be edited or deleted individually. The only removal is a full progress reset, which clears all journeys.
- Discoveries, XP, levels, and achievements are derived from the stored journeys, so a full reset clears them too.

When the app is unsure which vehicle the player rode, it asks one question instead of listing every stop.

## Prototype boundaries

Included:

- Live journeys that start with one tap and match rides to vehicles.
- Personal discovery state.
- Map progress visualization.
- Journey results and reward reveal.
- XP, levels, starter achievements, and challenges.
- A basic profile and journey history.

Not included:

- Rewards or map discovery for routes and route segments.
- XP for using a transport mode for the first time.
- Editing or deleting individual accepted journeys.
- Route planning or navigation.
- Detecting a journey without tapping Start.
- Showing live vehicle positions to the player.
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
- Does a live journey feel effortless, and does the app recognize rides reliably?
- Does the player want to complete another journey?

## Completion criteria

The first playable is successful when a test journey can move through the entire core loop and update persistent player progress:

`Explore -> Start -> Ride -> Finish -> Verify -> Reveal rewards -> Updated map and profile`

Visual polish matters at the reveal moment, but production-grade ride matching does not.
