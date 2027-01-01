# HelStop

HelStop is a Helsinki-region public-transport exploration game where completed transit trips reveal the HSL network and build a personal map of discovered places.

## Language

### Network & Geography

**HSL Service Area**:
The nine-municipality Helsinki public-transport region operated by HSL.
_Avoid_: Helsinki area, local region, coverage zone

**Transport Mode**:
A category of public transport operating within the **HSL Service Area**—**Metro**, **Commuter Rail**, Tram, Bus, or Ferry.
_Avoid_: Vehicle type, transit type, mode of travel

**Metro**:
The Helsinki underground and rapid-transit rail **Transport Mode**.
_Avoid_: Subway, underground

**Commuter Rail**:
The HSL suburban and regional train **Transport Mode** (abbreviated as *Rail* in compact UI labels).
_Avoid_: Train, heavy rail, local rail

**Stop**:
An individual public-transport boarding point, such as a bus bay, tram stop, or station platform, that may belong to a parent **Station**.
_Avoid_: Node, pin, point, platform stop

**Station**:
A multi-platform transit hub that groups its child **Stops** under a single shared identity.
_Avoid_: Hub, terminal, complex

**Transit Location**:
A single discoverable place on the HSL network—either a **Station** (representing all of its grouped child **Stops**) or a standalone **Stop** with no parent **Station**.
_Avoid_: Rolled-up location, canonical location, stop-or-station

**Station Grouping**:
The rule that collapses child **Stops** sharing a parent **Station** into one **Transit Location** for map display, **Discovery** identity, and progress counting while merging their **Transport Modes**.
_Avoid_: Roll-up, rolling up, stop deduplication

**Live Vehicle**:
An HSL vehicle that is reporting its position while it runs a **Vehicle Trip**.
_Avoid_: Tracked vehicle, active vehicle

**Vehicle Trip**:
One scheduled run of a route on one operating day, with all of its **Stops** in order. A **Ride** covers part of one.
_Avoid_: Departure, run, journey

**City Preview**:
Browsing the Explore map anchored to central Helsinki when the player is physically outside the **HSL Service Area** or has no device location fix.
_Avoid_: Remote mode, remote exploration, exploring remotely

### Exploration & Progression

**Journey**:
A completed and accepted public-transport outing, made of one or more **Verified Rides**, with its visited **Stops** and a recorded path. It cannot be edited or deleted individually once accepted; only a full progress reset removes it.
_Avoid_: Trip, session

**Ongoing Journey**:
A live outing that has been started but not yet accepted as a **Journey**, from tapping Start until its **Rides** are verified or rejected.
_Avoid_: Recording, active journey, draft journey, session

**Ride**:
One continuous trip on a single HSL vehicle, from a **Boarding Stop** to an **Exit Stop**. Changing vehicles starts a new **Ride**.
_Avoid_: Leg, segment, trip

**Boarding Stop**:
The first **Stop** where the player is confirmed on board the vehicle of a **Ride**.
_Avoid_: Origin, start stop, departure stop

**Exit Stop**:
The last **Stop** of a **Ride**, where the player leaves the vehicle.
_Avoid_: Destination, end stop, arrival stop

**Verified Ride**:
A **Ride** with enough evidence that the player travelled on that vehicle, or on one of the vehicles of an **Undecided Ride**. Only **Verified Rides** become part of a live **Journey**.
_Avoid_: Confirmed trip, valid ride

**Pending Ride**:
A **Ride** already matched to a vehicle, with offline parts that still need checking before it can become a **Verified Ride**.
_Avoid_: Offline ride, unverified ride

**Undecided Ride**:
A **Ride** that fits more than one **Live Vehicle**, where the choice changes which **Transit Locations** count. The player is asked which vehicle it was.
_Avoid_: Ambiguous ride, uncertain ride

**Discovery**:
The record, derived from accepted **Journeys**, that the player has visited a **Transit Location** at least once.
_Avoid_: Visit, unlock, check-in

**Tracked Mode**:
A **Transport Mode** that has a **Mode Stop Catalog** and tracks network completion progress (**Metro**, **Commuter Rail**, Tram, and Ferry).
_Avoid_: Catalog mode, progress mode

**Mode Stop Catalog**:
The reference directory of all HSL **Transit Locations** served by one **Tracked Mode**, used as the denominator for mode completion progress.
_Avoid_: Mode catalog, mode list, network catalog

**Territory**:
A named geographic area within the **HSL Service Area**, defined by polygon boundaries, that tracks local **Discovery** progress.
_Avoid_: District, zone, neighborhood

**Visited Territory**:
A **Territory** with at least one **Discovery**. It only counts as explored once it reaches its **Territory Milestone**.
_Avoid_: Explored territory, entered territory

**Territory Milestone**:
The initial **Discovery** threshold in a **Territory**, marking the **Territory** as explored and unlocking its exploration **Achievement**.
_Avoid_: Exploration goal, target count

**Territory Claim**:
The higher **Discovery** threshold in a **Territory**, marking the **Territory** as fully claimed and unlocking its claim **Achievement**.
_Avoid_: Territory completion, capture, conquer

**Achievement**:
A tiered exploration milestone unlocked by meeting overall or **Territory**-specific criteria.
_Avoid_: Badge, trophy

**Challenge**:
A goal from one fixed, ordered list that awards XP once, when it is completed. It can be completed before it is suggested.
_Avoid_: Quest, mission, daily task

**Suggested Challenge**:
The first unfinished **Challenge** in the list, offered to guide the player toward their next **Journey**.
_Avoid_: Current challenge, active challenge

**Next Achievement**:
The locked **Achievement** that needs the fewest further **Discoveries**, offered in place of the **Suggested Challenge** once every **Challenge** is complete.
_Avoid_: Suggested achievement, eighth challenge

**Progression**:
The derived summary of a player's **Discoveries**, XP, level, **Territory** progress, **Mode Stop Catalog** progress, **Achievements**, and **Challenges** computed from accepted **Journeys**.
_Avoid_: Profile state, player stats

### Data & Storage Roles

**Remote Source**:
An external network API (such as Digitransit/HSL) providing live transit network data.
_Avoid_: Backend, server, online loader

**Durable Store**:
Device-persisted user data that serves as the authoritative source of truth and never expires (such as accepted **Journeys**).
_Avoid_: Local cache, database cache

**API Cache**:
A disposable, expiring local copy of **Remote Source** data that speeds up reads and supports offline continuity, and can be cleared without losing user **Progression**.
_Avoid_: Local store, offline data

**Bundled Asset**:
Read-only reference data packaged inside the app release, used for authoritative static game definitions (such as **Territories**) or as a **Bundled Fallback**.
_Avoid_: Seed data, mock data, offline loader

**Bundled Fallback**:
A **Bundled Asset** snapshot of transit locations used as a degraded substitute when neither a **Remote Source** nor an **API Cache** entry is available.
_Avoid_: Offline cache, fixture data
