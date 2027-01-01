---
status: accepted
---

# Ride-based journeys

A live **Journey** is made of **Rides**: trips on real HSL vehicles that the app identifies by comparing the player's location with HSL's live vehicle positions. Each **Ride** supplies every **Stop** from its **Boarding Stop** to its **Exit Stop**, so the player only has to tap Start. This replaces the earlier plan in `JON-12` to detect **Stops** by GPS proximity.

GPS proximity answers "which **Stops** did the phone come near?", which is the wrong question. It misses underground **Metro** **Stations**, can skip **Stops** at speed, and counts **Stops** the player only passed on foot or by car. Knowing the vehicle answers "what did the player ride?", and the vehicle's trip already lists its **Stops** in order. The decision was made in `JON-12` on 2026-12-23.

ADR-0002 still defines **Progression**. Rewards remain based on **Transit Locations**, **Territories**, and **Mode Stop Catalogs** only.

## Ongoing Journey rules

| Topic | Rule |
|---|---|
| Start | One tap on Explore. The app asks for precise location if it is missing. There is no picker and no destination. |
| Contents | An **Ongoing Journey** can contain many **Rides**. Changing vehicles continues the same one. Walking between **Rides** is part of the path but earns nothing. |
| End | The player taps Finish, or the **Ongoing Journey** ends by itself about 15 minutes after the last **Ride**. |
| Acceptance | **Verified Rides** become a **Journey** automatically. There is no stop-by-stop review. |
| Partly verified | **Verified Rides** are kept. The others are dropped and the player is told why. |
| Nothing verified | No **Journey** is saved. The player sees the path once, with the reason. |
| Interrupted | The **Ongoing Journey** is saved as it goes and resumes when the app restarts. |

## Ride evidence

A **Ride** is verified when all three are true:

1. The player was at a **Stop** while the vehicle was there.
2. The player moved along with that vehicle.
3. The player and the vehicle separated at or near a later **Stop**.

Two cases need different evidence:

- **Started late**: when the player taps Start after boarding, the **Ride** counts from the first **Stop** where they are confirmed on board.
- **Underground Metro**: movement often cannot be followed in a tunnel. Entering one **Station** and coming out at another is enough when a real train fits both times.

In tunnels a phone can keep reporting a **Station** the train has already left. For **Metro**, only accurate locations away from the train therefore show that the player left it. When the player is with the same train again later, both parts are one **Ride**. The cost is that getting off and soon boarding the same train again can count as one **Ride**. Two more cases look the same as a real **Ride** and cannot be told apart: an old location that lasts until the next train has passed can move the rest of the **Ride** to that train, and wrong locations at the next **Station** can count that **Station** when they last until the train has left it or the **Journey** ends. A **Station** the phone can only have jumped to is not counted as the start. When the joined parts do not end in a proven exit, they are judged separately, so joining never loses a **Ride**. This was added in `JON-67` after recorded trips lost their first **Stations**.

Tapping Finish while the vehicle is at a later **Stop** counts as getting off there. Between **Stops** the **Ride** is not verified, because the third point is missing.

Locations that Android marks as fake are rejected, except in debug builds, where they are used for testing.

## Uncertain and offline rides

- **Two possible vehicles**: when the answer changes which **Transit Locations** count, the app asks as soon as it is unsure, using a notification in the background or the Journey Strip in the app. When several **Rides** have an open question, the latest one is asked about first, because the player remembers it best. An unanswered question is asked once more before the reveal, with a sound. Two trains that serve the same **Stations** from different platforms need no question, also while one of them is slightly behind the other. Vehicles that have served the same **Stations** so far are one choice, which names every route behind it, such as "Tram 4 or 7". An answer covers all of them, and it decides the route even when the other choices turn out to serve the same **Stations**. As long as the chosen vehicles serve the same **Stations**, the player is not asked again and the best match gives the route. When one of them no longer fits, the others take its place. If the vehicles that are left went to different **Stations**, the player is asked again, but only about those the player has not turned down. A vehicle that only appears after the answer is left out while all the chosen ones are possible. "Not sure" about the second question keeps what these vehicles share. A vehicle that was turned down counts again only when all the others the player was asked about are ruled out. The player is then asked again, unless every vehicle that is left served the same **Stations**.
- **"Not sure"**: keeps only the **Transit Locations** both trips share, even when the platforms differ. The first and last of them become the **Boarding Stop** and **Exit Stop**. The **Ride** saves its **Transport Mode** when both vehicles have the same one, but no route or direction. While the player is still on board, the trips can come to share something later. When they share nothing once the **Ride** is over and its offline parts are checked, the **Ride** is dropped and the player is told why. This was decided on 2026-12-28. The earlier rule compared single **Stops**, which can lose a **Ride** on one of two parallel trains.
- **Partly offline**: every **Ride** needs at least one online stretch where its actual vehicle is matched. Location and time are saved for the offline parts and checked against that same trip once the phone is online. Until then it is a **Pending Ride**, and it holds back the whole **Ongoing Journey** and its reveal for up to 24 hours. After that, only the **Rides** that passed are accepted.
- **Never matched online**: the **Ride** is not verified. HSL's feed shows only current positions, and no documented way to look up past ones was found.

## Considered Options

- **Ride matching vs. GPS proximity**: Proximity needs no live feed and is simpler to build, but it has the problems described above. It also needs a stop-by-stop review to remove mistakes, which is the kind of input this design avoids.
- **Requiring a live match vs. accepting a timetable match**: A timetable match would save fully offline **Rides**, but it proves only that a trip was scheduled, not that the player was on it.
- **One tap vs. fully automatic detection**: Automatic detection needs "always allow" location, uses more battery, and can create **Journeys** the player did not intend. It can be added later on top of the same matching.
- **Automatic acceptance vs. stop-by-stop review**: Evidence for each **Ride** makes a full review unnecessary. One question about the vehicle is easier to answer than a list of **Stops**.
- **Checks on the phone vs. our own server**: A server could record the feed, check offline **Rides** later, and resist tampering better. It would also mean accounts, running costs, and sending location history off the phone. There are no leaderboards or prizes to protect.

## Consequences

- Live **Journeys** depend on HSL's feed. When the feed is down for a whole **Ride**, that **Ride** is lost. `JON-55` confirmed that the feed is open under CC BY 4.0 and needs no login. HSL publishes no connection limit for it, and may limit heavy users. Nearby vehicles are therefore requested for a small area only, and a lost connection is retried every 30 seconds.
- Live vehicle positions are used only behind the scenes. Showing vehicles on the map, route planning, and departure times remain out of scope.
- Each **Ride** saves its **Transport Mode**, route, direction, **Boarding Stop**, and **Exit Stop**, except for what "Not sure" leaves open. Accepted **Journeys** are immutable, so details that are not saved now could never be used by later rewards. No current reward uses them.
- **Journeys** accepted before this change have no **Rides** and stay valid.
- Location history stays on the phone for now. Moving parts of this to a server is possible later, and then needs the player's consent (`docs/adr/0006-diagnostics-with-consent.md`). Asking the feed for nearby vehicles reveals roughly which area the player is in.
- Explore shows the state of the **Ongoing Journey**, and feature modules cannot depend on each other. Tracking it and matching its **Rides** must therefore live below the feature layer.
- The checks stop casual cheating, not someone who controls their own phone.
- Following a live vehicle with a fake location tests the flow, but not real GPS noise or tunnels. Matching limits stay provisional until they are checked on real **Rides**.
- Simulated journeys, which the player could play back without travelling, were removed on 2026-12-28 (`JON-53`). They existed to test the reward loop, but earned the same rewards as real travel. Fake rides in debug builds now test the loop instead. Simulated journeys that were already accepted stay valid **Journeys**.
