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
5. Reveal newly discovered stops, route segments, routes, and transport modes.
6. Award XP and unlock any completed achievements.
7. Suggest one understandable challenge for a future journey.

## Primary screens

### Explore

The default screen and emotional center of the product.

It shows:

- The Helsinki-region transit network.
- Discovered stops and route segments in color.
- Undiscovered network elements in a quiet, subdued style.
- Current player level and progress.
- One suggested challenge.
- A prominent **Start journey** action.

The map should make progress visible without requiring the player to read statistics.

### Journey in progress

A deliberately simple recording state.

It shows:

- That recording is active.
- Elapsed time.
- Recently recognized stop or route, when available.
- A clear **Finish journey** action.

It does not provide turn-by-turn directions.

### Journey results

The reward moment after finishing a journey.

It reveals rewards in this order:

1. Journey path.
2. Newly discovered stops and segments.
3. Newly discovered route or transport mode.
4. XP earned and level progress.
5. Achievement unlocks.
6. A suggested next challenge.

The reveal should feel celebratory but remain quick and skippable.

### Profile

A summary of long-term progress.

It shows:

- Player level and total XP.
- Unique stops, routes, segments, and modes discovered.
- Achievement collection.
- Journey history.

## Initial progression rules

Exact values will be tuned after trying the prototype.

| Event | Initial reward |
|---|---:|
| Discover a stop or station | 10 XP |
| Discover a route segment | 2 XP |
| Travel on a route for the first time | 50 XP |
| Use a transport mode for the first time | 100 XP |
| Complete an achievement | Defined by achievement tier |
| Repeat an already discovered journey | Small completion XP only |

Rewards should favor breadth of exploration over repeatedly farming one commute.

## Starter achievements

The first playable should use a small set whose progress is easy to understand.

| Achievement | Requirement |
|---|---|
| First Ride | Complete the first journey |
| Getting Around | Discover 10 unique stops |
| Tram Taster | Complete a journey containing a tram segment |
| Metro Explorer | Discover 5 metro stations |
| Multimodal | Use 3 different public-transport modes |
| Route Collector | Travel on 5 unique routes |

## Journey capture

The first playable uses explicit **Start journey** and **Finish journey** controls.

During development, it must also support simulated journeys. This allows the reward loop and map reveal to be tested repeatedly without physically traveling for every iteration.

Automatic background journey detection is deferred until the core experience proves enjoyable.

## Discovery rules

For the first playable:

- A stop is discovered when it is part of an accepted completed journey.
- A route segment is discovered when the accepted journey travels between its two adjacent stops.
- A route is discovered when at least one segment on that route is accepted.
- A transport mode is discovered when an accepted journey contains a leg using that mode.
- Previously discovered items remain part of history even when later journeys are deleted; changing this rule is a future product decision.

The player should review detected journey details before accepting rewards when detection is uncertain.

## Prototype boundaries

Included:

- Manual journey recording state.
- Simulated journey data.
- Personal discovery state.
- Map progress visualization.
- Journey results and reward reveal.
- XP, levels, and six starter achievements.
- A basic profile and journey history.

Not included:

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
- Which reward creates the most curiosity: stops, routes, modes, XP, or achievements?
- Does the suggested challenge create a believable reason to explore?
- Is manual journey recording acceptable at this stage?
- Does the player want to complete another journey?

## Completion criteria

The first playable is successful when a test journey can move through the entire core loop and update persistent player progress:

`Explore -> Start -> Record or simulate -> Finish -> Review -> Reveal rewards -> Updated map and profile`

Visual polish matters at the reveal moment, but production-grade journey detection does not.
