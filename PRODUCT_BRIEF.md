# HSLNav Product Brief

## Product idea

HSLNav is a public-transport exploration game for the Helsinki region.

It is not primarily a route planner or turn-by-turn navigation app. It makes everyday travel more enjoyable by recognizing real public-transport journeys and turning them into visible progress, discoveries, challenges, and achievements.

## Product promise

Travel around Helsinki. Discover the network. Build a personal map of everywhere you have been.

## Core experience

This section describes the long-term product. The first version discovers stops and stations only; routes, route segments, and first-time-mode rewards come later. See [ADR-0002](docs/adr/0002-stops-only-v1-domain-model.md). [ADR-0004](docs/adr/0004-ride-based-journeys.md) describes how journeys are recognized.

1. The player travels using public transport.
2. HSLNav recognizes the journey with minimal interaction.
3. Stops, stations, routes, transport modes, and areas are discovered.
4. The journey awards progress, XP, and relevant achievements.
5. The player's transit map becomes richer and more colorful.
6. HSLNav suggests a new achievable challenge for a future journey.

## Product pillars

### Effortless

The game should enhance a journey without requiring the player to keep the app open or repeatedly check in.

### Exploratory

Progress should encourage players to experience more of the HSL network and the Helsinki region, not merely repeat the shortest commute.

### Personal

The central artifact is the player's own history and discovered transit map. Progress should feel meaningful even without competition or social features.

### Trustworthy

Journey detection, discoveries, and rewards must be understandable. When detection is uncertain, the app should ask one clear question. When it cannot verify a ride, it should say why.

### Healthy and safe

Challenges must never reward unsafe travel, fare evasion, unnecessary late-night travel, or behavior that inconveniences other passengers.

## Signature feature: the discovered network

The map begins largely unexplored. As the player travels, visited stops and stations become visible and colorful. Completed route segments will join them in a later version.

The map should answer:

- Where have I traveled?
- Which stops and stations have I discovered? (Later: which routes?)
- What is still nearby and unexplored?
- What could I complete next?

This is more than a trip-history map. It is the primary expression of long-term progress.

## Achievement families

These are long-term directions. `FIRST_PLAYABLE.md` lists the achievements in the first version.

### Network explorer

- Discover a number of unique stops or stations.
- Visit every station on a metro or rail branch.
- Discover stops across multiple municipalities or districts.

### Route collector (later)

- Travel on a new route.
- Complete all segments of a route over one or more journeys.
- Complete a themed collection of routes.

### Multimodal traveler (later)

- Use bus, tram, metro, commuter rail, light rail, and ferry.
- Combine several modes in one verified journey.

### Local adventurer

- Discover selected neighborhoods, landmarks, or seasonal destinations.
- Complete curated exploration challenges.

### Personal milestones

- Reach distance, journey, stop, and route milestones.
- Reflect meaningful habits without depending on fragile daily streaks.

## First convincing version

The first version should prove that discovering the transit network is enjoyable.

It should include:

- A clear player profile and progression summary.
- Live journeys that start with one tap and verify the vehicles ridden.
- Discovery of stops and stations, with Territory and Mode Stop Catalog progress.
- A personal exploration map.
- XP or another simple progression measure.
- A small, carefully designed achievement collection.
- Journey history.
- One suggested challenge at a time.

It does not initially need:

- Route, route segment, or per-leg route discovery.
- Deletion of individual accepted journeys.
- Full route planning.
- Turn-by-turn navigation.
- Live vehicle tracking as a user-facing feature.
- Social feeds, leaderboards, or direct competition.
- A large achievement catalog.
- Rewards with monetary value.

## Important product questions

ADR-0004 answers questions 1 to 3 for the first version: the player starts with one tap, a ride is matched to a real vehicle, and the app asks which vehicle it was when unsure. The other questions guide later work.

1. Does the player explicitly start and stop a journey, or should detection be automatic?
2. What evidence makes a journey, route, stop, or segment count as discovered?
3. How can the player correct an incorrectly detected journey?
4. Does progress live only on the device, or require an account and cloud sync?
5. Should XP represent distance, time, discoveries, completed challenges, or a balanced combination?
6. How should repeated commute travel remain satisfying without becoming the fastest way to farm progress?
7. What information can HSL and Digitransit APIs reliably provide for recognition and map progress?
8. How should background location and journey history be explained so the privacy tradeoff is clear?

## Initial success signal

The concept is working when a player finishes an ordinary journey, enjoys seeing new parts of the network revealed, and feels curious about where to travel next.

## Current direction

Product discovery comes before a new engineering checklist. The agreed next step is the first playable described in `FIRST_PLAYABLE.md`: record or simulate a journey, reveal the discovered network, award a small set of rewards, and evaluate whether the loop creates a desire to explore again.
