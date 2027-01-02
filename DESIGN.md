# HelStop Design Contract — Helsinki Street Tactile

This document is the authoritative visual, cartographic, typographic, and motion contract for **HelStop**. It replaces the earlier **Nordic Slate & Baltic Mist** monochrome direction.

Penpot source:

- [HelStop — Explore](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=48990264-9594-81a5-8009-2ed390077c74&page-id=51be3c51-43df-80c3-8009-217dd550f3ba): Explore, the ongoing journey on every tab, and the rewards
- [HelStop — Journey](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=af0d4999-2a12-80e9-8009-2ed390a50478&page-id=af0d4999-2a12-80e9-8009-2ed390a50479): journey history and journey details
- [HelStop — Profile](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=48990264-9594-81a5-8009-2ed390b98fa9&page-id=48990264-9594-81a5-8009-2ed390b98faa): Profile, diagnostics consent, and the privacy notice
- [HelStop Design System](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=f432ccc7-88a4-805f-8009-217dea1b9118&page-id=51be3c51-43df-80c3-8009-217dd550f3ba): tokens and components
- [HSLNav — First Playable](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=569269c4-3cd3-806d-8009-218f4d071ce9&page-id=51be3c51-43df-80c3-8009-217dd550f3ba): the first version of the core loop, kept unchanged as history. Do not build from it

---

## 1. Design Thesis

> **Bold Daylight Street meets Tactile Transit Game.**

HelStop is a Helsinki public-transport exploration game, not a clinical commuter utility. The interface should feel like a living Helsinki street map crossed with a crisp, tactile transit poster and a joyful personal explorer's passport:

- **Urban & unmistakable**: Grounded in warm concrete/paper daylight surfaces, crisp dark asphalt ink outlines, geometric transit-signage typography, and authentic Helsinki HSL mode colors.
- **Game-like without clutter**: Color always *means* something (a transport mode, a discovery, or a reward). Structural chrome stays warm and neutral so the Helsinki map, unlocked transit network, and gold progression rewards command attention.
- **Built for sunlight and movement**: High-contrast daylight polarity first, generous touch targets (`>= 48dp`), tabular numerals, and deliberate energy pacing (inviting on Explore, calm during a ride, electric at the reveal, proud on Profile).
- **Dark Mode**: Explicitly deferred until after the First Playable milestone so v1 ships one deeply crafted, outdoor-tested daylight system.

---

## 2. Color Contract

All colors live in `:core:designsystem` (`HelStopColors` / `HelStopTheme.colors`). Raw `Color(0x...)` literals outside `:core:designsystem` and Material 3 `secondaryContainer` / `tertiaryContainer` usage in `:feature:*` or `:app` remain forbidden by automated guardrails.

### 2.1 Structural Neutrals & Ink

| Token | Hex | Role | Min Contrast |
|---|---|---|---|
| `canvas` | `#F6F4EE` | Warm concrete/paper screen background for non-map surfaces | — |
| `surface` | `#FFFFFF` | Crisp elevated card, sheet, chip, and map pin halo fill | — |
| `surfaceSubtle` | `#EAE6DC` | Warm stone inactive chip fill, progress bar track, secondary fill | — |
| `hairline` | `#D4CFC4` | `1dp` internal list dividers and quiet structural rules | — |
| `borderStrong` | `#14191F` | `1.5dp` crisp ink outline on tactile buttons, floating map cards, active pills, and bottom nav top edge | — |
| `inkPrimary` | `#14191F` | Deep asphalt ink for headings, labels, stop names, and dark text on bright fills | `>= 15.0:1` on `canvas` (`16.06:1`), `>= 17.0:1` on `surface` (`17.67:1`) |
| `inkSecondary` | `#444D57` | Body copy, subtitles, secondary icons | `>= 7.0:1` on `canvas` (`7.81:1`) |
| `inkMuted` | `#5C6670` | Captions, metadata, placeholders, inactive nav items | `>= 4.5:1` on `canvas` (`5.32:1`) and `surfaceSubtle` (`4.69:1`) |

### 2.2 Primary Brand Action (Vibrant Helsinki Tram Green)

Primary go-actions (**Start Journey**, accept, continue) use Helsinki Tram Green so the main exploration CTA naturally signals *Go / Explore* without clashing with Metro Orange, Bus Blue, Rail Violet, or Reward Gold.

| Token | Hex | Role | Min Contrast |
|---|---|---|---|
| `action` | `#008552` | Primary CTA fill, active progress accent, default accent | `4.69:1` with `onAction` (`#FFFFFF`) |
| `actionPressed` | `#006B42` | Pressed fill and `3dp` tactile bottom-lip shadow of primary CTA | `6.60:1` with `onAction` (`#FFFFFF`) |
| `onAction` | `#FFFFFF` | Text and icons on `action` / `actionPressed` | `>= 4.5:1` |
| `actionSoft` | `#DFF3EA` | Soft green highlight container | — |
| `actionOnSoft` | `#005936` | Text and icons on `actionSoft` or green text on `canvas` | `7.31:1` on `actionSoft` |

### 2.3 Authentic HSL Transit Mode Palette

Mode colors drive discovered stop pins, mode filter chips, mode badges, and Profile mastery bars.

**Contrast & Ink-on-Color Rule (Mandatory):**
- **Bright fills** (`modeMetro`, `modeFerry`, `reward`) ALWAYS pair with **dark ink (`#14191F`)** on solid badges/pills.
- **Deep fills** (`modeTram`, `modeBus`, `modeRail`, `live`) ALWAYS pair with **white ink (`#FFFFFF`)** on solid badges/pills.
- Whenever a mode or reward color is rendered as **text or icon on `canvas` / `surface` / `*Soft`**, use its darkened `*OnSoft` text-safe token.

| Mode | Fill Token | Fill Hex | On-Fill Ink | Soft Container | Text-Safe (`*OnSoft`) | Verified Contrasts |
|---|---|---|---|---|---|---|
| **Metro** | `modeMetro` | `#FF6319` | `#14191F` | `#FFE8DC` | `#9E3500` | `5.93:1` solid / `6.02:1` soft |
| **Tram / Light Rail** | `modeTram` | `#008552` | `#FFFFFF` | `#DFF3EA` | `#005936` | `4.69:1` solid / `7.31:1` soft |
| **Bus** | `modeBus` | `#006CB5` | `#FFFFFF` | `#DFF0FC` | `#004B80` | `5.51:1` solid / `7.77:1` soft |
| **Commuter Rail** | `modeRail` | `#7D3B8A` | `#FFFFFF` | `#F1E3F5` | `#5A2466` | `7.33:1` solid / `9.07:1` soft |
| **Ferry** | `modeFerry` | `#00B9E4` | `#14191F` | `#DCF6FC` | `#005E75` | `7.62:1` solid / `6.52:1` soft |

### 2.4 Rewards, Ongoing Journey & Map Neutrals

| Token | Hex | On-Fill Ink | Soft / Lip | Role | Verified Contrasts |
|---|---|---|---|---|---|
| `reward` | `#FFB800` | `#14191F` | lip `#CC9300`, soft `#FFF3CC`, onSoft `#7A5200` | XP pills (`+10 XP`), Level HUD badge, progress glow, unlocked achievements | `10.19:1` solid / `6.24:1` soft / `6.29:1` on canvas |
| `live` | `#D93829` | `#FFFFFF` | lip `#A8261B`, soft `#FCE5E3`, onSoft `#A32217` | Pulsing ongoing-journey dot, the ongoing journey's trail, and destructive text such as **Finish anyway**. Never the fill of **Finish** | `4.62:1` solid / `6.24:1` soft |
| `undiscoveredPin` | `#6E7782` | `#FFFFFF` | — | Hollow undiscovered stop stroke (`2dp` on `#FFFFFF` center) and unchecked controls | `4.54:1` on `surface` / `4.13:1` on `canvas` |

### 2.5 Material 3 ColorScheme Mapping

Map standard M3 slots cleanly onto `HelStopColors`:
- `primary = action`, `onPrimary = onAction`, `primaryContainer = actionSoft`, `onPrimaryContainer = actionOnSoft`
- `background = canvas`, `surface = surface`, `surfaceVariant = surfaceSubtle`, `surfaceTint = Color.Transparent`
- `onBackground = inkPrimary`, `onSurface = inkPrimary`, `onSurfaceVariant = inkSecondary`
- `outline = borderStrong`, `outlineVariant = hairline`
- `error = live`, `onError = onAction`, `errorContainer = liveSoft`, `onErrorContainer = liveOnSoft`
- `secondary` / `tertiary` containers stay mapped to `surfaceSubtle` with `inkPrimary` so M3 defaults never introduce rogue hues; mode and reward colors are always applied explicitly via `HelStopTheme.colors`.

---

## 3. Surface Language — Street Tactile

Our craft language is **Street Tactile (Hybrid)**: clean, high-contrast urban HUD over the map, paired with chunky tactile physicality on key interactive controls and celebratory cards.

- **Tactile Primary CTAs & Key Chips**:
  - `1.5dp` solid `borderStrong` (`#14191F`) border.
  - `3dp` solid bottom lip (`actionPressed` or `borderStrong` depending on variant) that physically collapses to `0dp` when pressed while the button translates down `3dp`.
  - Corner radii: `14dp` for primary CTAs, `999dp` (pill) for filter chips and HUD badges, `18dp` for floating cards and challenge cards, `24dp` top corners for bottom sheets.
- **Floating Map Elements (Level and Territory pills, Recenter button)**:
  - `surface` (`#FFFFFF`) fill, `1.5dp` `borderStrong` outline, crisp `3dp` bottom offset shadow (`borderStrong` at `100%` or `85%` alpha for poster crispness — no muddy large blur halos).
- **Quiet In-Sheet / In-Screen Content**:
  - Inside the Explore Panel and Profile lists, do **not** nest bordered cards. Use full-width `HelStopListRow` items separated by `1dp` `hairline` (`#D4CFC4`) dividers so lists scan cleanly and stay calm.
- **Secondary Button**: `surface` fill, `1.5dp` ink border, `14dp` corners, and no lip, so it is calmer than a primary CTA. Two answers that must be equal, such as those about crash and problem reports, are both secondary buttons of the same size.
- **Switch**: `action` track with a white thumb when on, `surfaceSubtle` track with an `inkSecondary` thumb when off, always with a `1.5dp` ink border. The whole row is the touch target, and the row says *On* or *Off*, so color is never the only sign.
- **Confirmation Dialog**: only before something that cannot be undone. `surface`, `1.5dp` ink border, `24dp` corners, over a dimmed screen. The title asks the question, and the text says what will be lost. The safe choice comes first as the primary CTA, and the other is a secondary button below it. Both say what they do, never *OK* or *Yes*.
- **Bottom Navigation Bar (`Explore`, `Journeys`, `Profile`)**:
  - `surface` (`#FFFFFF`) background with a crisp `1.5dp` `borderStrong` top border.
  - Active tab sits inside a tactile pill (`actionSoft` fill + `1.5dp` `borderStrong` outline, `actionOnSoft` icon and bold label); inactive tabs use `inkMuted`.
  - With large text (font scale above `1.15`), the label moves below the icon and the pill becomes an `18dp` rounded rectangle. On the narrowest screens (`320dp`) it also shrinks slightly instead of being cut off.

---

## 4. Typography

Replace generic system `SansSerif` with two bundled geometric/humanist fonts (stored in `:core:designsystem` `res/font/`):

- **Display / Urban Signage (`Space Grotesk`)**: Used for `displaySmall`, `headlineSmall`, `titleLarge`, `titleMedium`, `labelLarge`, level numbers, XP pills, stop titles, and Territory names. Gives crisp transit-board character.
- **Body / Readable UI (`Plus Jakarta Sans`)**: Used for `titleSmall`, `bodyLarge`, `bodyMedium`, `bodySmall`, `labelMedium`, and `labelSmall` (list subtitles, descriptions, helper copy, metadata).
- **Mandatory Tabular Numerals (`tnum`)**: Every timer, XP counter, distance, stop ratio, and level metric uses `fontFeatureSettings = "tnum"` (`HelStopTabularText` / `.tabularNums()`).

| Role | Font Family | Weight | Size / Line Height | Tracking | Usage |
|---|---|---|---|---|---|
| `displaySmall` | Space Grotesk | Bold (700) | `30sp / 34sp` | `-0.025em` | Reveal XP total, hero level number (`tnum`) |
| `headlineSmall` | Space Grotesk | Bold (700) | `22sp / 27sp` | `-0.02em` | Screen titles, achievement unlock title |
| `titleLarge` | Space Grotesk | Bold (700) | `18sp / 24sp` | `-0.015em` | Sheet headers, Challenge headline, stop and notice titles |
| `titleMedium` | Space Grotesk | Bold (700) | `16sp / 22sp` | `-0.01em` | Card titles |
| `titleSmall` | Plus Jakarta Sans | SemiBold (600) | `14sp / 20sp` | `0em` | List row titles (single-line ellipsized), and the names of Achievements and modes on Profile |
| `bodyLarge` | Plus Jakarta Sans | Regular (400) | `15sp / 22sp` | `0em` | Primary descriptions, onboarding/empty copy |
| `bodyMedium` | Plus Jakarta Sans | Regular (400) | `14sp / 20sp` | `0em` | Secondary descriptions, challenge details |
| `bodySmall` | Plus Jakarta Sans | Regular (400) | `13sp / 18sp` | `0em` | Supporting metadata |
| `labelLarge` | Space Grotesk | Bold (700) | `15sp / 20sp` | `0em` | Primary CTA labels, prominent pill labels |
| `labelMedium` | Plus Jakarta Sans | SemiBold (600) | `12sp / 16sp` | `0.01em` | Filter chips, `+10 XP` badges, row subtitles |
| `labelSmall` | Plus Jakarta Sans | Bold (700) | `11sp / 14sp` | `0.02em` | Bottom nav labels, micro badges, mode tags |

---

## 5. Cartography & Discovery Map (`:core:maps`)

- **Engine & Basemap**: MapLibre Compose using **OpenFreeMap `liberty`** (`https://tiles.openfreemap.org/styles/liberty`), giving Helsinki full daylight streets, parks, archipelago water, and urban texture.
- **Territory Fog & Claimed Contrast**:
  - **Unclaimed territory**: Subtle desaturated cool-slate mist veil (`#14191F` at `10%` alpha) + dashed muted boundary stroke so unexplored areas visibly invite discovery without hiding street names.
  - **In-progress territory**: Soft warm tint (`#FFB800` at `12%` alpha) + `1.5dp` gold boundary stroke.
  - **Claimed territory**: Crisp clear map (mist lifted!) framed by a `2dp` saturated accent border (`action` or dominant mode tint at `14%` subtle fill edge).
- **Discovered vs. Undiscovered Stops**:
  - **Undiscovered stop**: Hollow `surface` (`#FFFFFF`) circle with `2dp` `undiscoveredPin` (`#6E7782`) stroke. Nearby undiscovered stops (or the active challenge target) display a gentle animated gold/accent beacon ring to pull curiosity.
  - **Discovered stop**: Solid HSL mode-colored fill with a crisp `2dp` `#FFFFFF` inner halo + `1dp` `#14191F` outer ring so it pops against both green parks and blue sea on `liberty`.
  - **Multi-Mode Hubs** (e.g., Kamppi, Rautatientori, Pasila): Colored by transit-hierarchy precedence:
    1. **Metro** (`#FF6319`)
    2. **Commuter Rail** (`#7D3B8A`)
    3. **Ferry** (`#00B9E4`)
    4. **Tram / Light Rail** (`#008552`)
    5. **Bus** (`#006CB5`)
    Rendered `25%` larger with a **double-ring hub halo** (white inner ring + `1.5dp` dark ink outer ring) so major interchanges visually anchor the Helsinki network.
- **Journey Trails (Recorded Paths)**:
  - Explore shows only the path of the ongoing journey, with a `live` (`#D93829`) core line. Paths of accepted journeys are shown one at a time in Journey Details (§7.5), so they never pile up on the map. Trails are not discovered routes or segments, which are deferred by `docs/adr/0002-stops-only-v1-domain-model.md`.
  - In Journey Details (§7.5), each ride is drawn in its mode color, with a `2dp` `#FFFFFF` / `#14191F` casing underneath a bold `4dp` core line (`LineCap.Round`, `LineJoin.Round`). Rides with an unknown mode, parts between rides, and journeys without saved rides use `undiscoveredPin`.
- **User Location Puck**:
  - Solid `borderStrong` + bright `action` / `modeBus` beacon core with a crisp white halo and a soft expanding radar pulse ring.

---

## 6. Motion & Sensory Contract (`HelStopMotion`)

All animations are built in **pure Jetpack Compose** (`Animatable`, `spring`, `Canvas`, `InfiniteTransition`) — no Lottie or Rive dependencies for First Playable.

**Reduced Motion Guarantee**: Always check `rememberReducedMotionEnabled()` (`ANIMATOR_DURATION_SCALE == 0f`). When enabled, disable ambient pulses, particle bursts, and bouncy overshoots; substitute instant or short (`<= 120ms`) cross-fades and keep all state updates immediate.

### 6.1 Four Signature Motion Pillars

1. **Tactile Press Physics (Buttons, Chips, HUD Pills)**
   - On press: translate `+3dp` vertically (collapsing the `3dp` bottom lip) + subtle `0.98f` scale with `spring(dampingRatio = 0.7f, stiffness = 900f)`.
   - On release: snappy rebound with `spring(dampingRatio = 0.55f, stiffness = 700f)`.
2. **Living Map**
   - User puck pulse: smooth `1800ms` infinite ease-out ring expansion + fade.
   - Nearby undiscovered stop / challenge target glint: gentle `2400ms` gold halo pulse (capped to at most 3–5 nearby targets so the map never feels noisy).
   - Stop selection / recenter: smooth `450ms` ease-out camera fly-to; selected pin scales up `1.25x` with bouncy spring (`dampingRatio = 0.5f, stiffness = 500f`).
3. **Choreographed Journey Reveal (Tap-to-Skip Always Supported)**
   Strict sequence matching `FIRST_PLAYABLE.md`:
   - *Beat 1 (`0–550ms`)*: The path draws along the map, and the Reward Panel slides up.
   - *Beat 2 (`450–950ms`)*: New stops pop in along the path with their names (`stagger = 80ms`, bouncy spring `dampingRatio = 0.48f, stiffness = 420f`) and expanding color halo ripples.
   - *Beat 3 (`900–1300ms`)*: The Territory Pill fills up. A Territory that is explored or claimed lights up on the map, and its row slides in.
   - *Beat 4 (`1200–1750ms`)*: The Gold XP counter rolls up (`tnum`) in the panel while the Level & XP Pill fills with a traveling highlight sweep.
   - *Beat 5 (`1700–2200ms`, if unlocked)*: The remaining rows stamp in (`scale 1.6f -> 1.0f`, `dampingRatio = 0.45f`). An Achievement or a new level adds a pure-Compose `Canvas` radial confetti/spark burst in HSL mode & gold colors.
   - *Skip rule*: Tapping anywhere but a button during Beats 1–5 immediately snaps to the completed summary state. With Reduced Motion it is shown from the start.
4. **Snappy Transitions (Sheets, Filters, Cards)**
   - Bottom sheet snaps and card entrances use `spring(dampingRatio = 0.78f, stiffness = 420f)` — crisp and lively, never sluggish.
   - Mode filter selection triggers a quick `220ms` color fill + bouncy chip pop (`dampingRatio = 0.55f, stiffness = 650f`).

### 6.2 Haptics & Audio Policy

Sound effects are **off / deferred** for First Playable so HelStop remains polite on quiet Helsinki trams and metros. Physical game feel comes from structured Android haptics (respecting system haptic settings):

| Event | Haptic Feedback |
|---|---|
| Tactile CTA press / filter chip toggle | Light click (`HapticFeedbackType.TextHandleMove` / `CLOCK_TICK`) |
| Stop tapped on map / sheet snap | Subtle tick |
| New stop revealed during Journey Results | Crisp confirm pulse (`CONFIRM`) |
| Achievement unlock / Level-up stamp | Celebratory double-pulse (`LONG_PRESS` / custom gentle vibration burst where supported) |

---

## 7. Core Loop Screen Blueprints

Each screen in the First Playable loop carries a deliberate emotional energy level:

### 7.1 Explore (Default Screen — *Inviting & Alive*)
- **Canvas**: Edge-to-edge OpenFreeMap `liberty` map with territory contrast, HSL-colored discovered pins, the ongoing journey's trail, hollow undiscovered rings, and gentle glint on nearby undiscovered targets.
- **Top HUD** (respecting status bar insets):
  - Compact **Level & XP Pill** (`reward` Gold badge + `LV X` + mini progress bar + ink border; taps through to Profile).
  - **Territory Pill**: the Territory's name, *3 / 8*, and a small progress bar. The bar fills up to the Territory Claim, and a mark on it shows the Milestone. In **City Preview** it has the name only, and while the app looks for the player it says *Finding you…*.
  - Horizontally scrollable **HSL Mode Filter Chips** (`All`, `Metro`, `Tram`, `Bus`, `Rail`, `Ferry`) — inactive chips are crisp `surface` with ink border; active chip fills with that mode's HSL color + tactile lip. The map, the list, and the counts follow the filter.
- **Recenter FAB**: Compact tactile square map button (`surface` fill, `1.5dp` ink border) that floats above the panel.
- **Explore Panel**: one `surface` panel on the bottom bar (`24dp` top corners, `1.5dp` ink top border, chunky drag pill). It has three parts, always in this order, and cannot be hidden. After **Start**, the **Journey Strip** takes its place.
  1. **Now row**: the one thing that matters now. It is the Suggested Challenge (progress ring, short text such as *Discover 8 stops*, Gold `+40 XP` pill), the selected stop, or a notice. After all challenges are complete, the Next Achievement takes the challenge's place in the same layout (*Claim Kallio & Sörnäinen*, `3/5`, Gold `+100 XP` pill). A title that does not fit wraps to a second line. With nothing left to suggest, the row goes away and the map gets its room.
  2. **CTA**: full-width tactile **Tram Green (`#008552`)** button with `3dp` `#006B42` bottom lip and crisp `#14191F` outline. It says **Start journey**, unless a notice needs something else first.
  3. **Stops line**: *12 stops nearby*, a *7 new* pill, and an arrow. A tap on it, or a swipe up, opens the list.
- **Open list**: *Nearby stops* with **Close**, up to just below the filter chips. The CTA stays at the bottom.
  - The nearest stop is first, whether it is discovered or not.
  - Full-width `HelStopListRow` stops with mode badge on the left and either a **Gold `+10 XP` pill** (undiscovered) or a **saturated mode check badge** (discovered) on the right.
  - In **City Preview**, its title is *Stops in central Helsinki*, the stops nearest to the center come first, and rows have no distance, because that would not be the distance from the player.
- **Selected stop**: a tap on a pin or a list row puts the stop in the Now row. Its pin grows, and the map moves so that the panel does not cover it.
  - An undiscovered stop has a hollow mode badge and the Gold `+10 XP` pill. A discovered stop has a filled mode badge, a check badge, and the day it was discovered (*Tram · 120 m · since 29 Dec*).
  - The close button, or a tap on the empty map, brings back what the row had before.
- **Notices**: a message sits in the part of the panel that it affects, never over the map. Two messages at once each have their own place, so nothing stacks or waits.
  - **Location and Start** use the Now row, and the CTA becomes the way out. There is always one big button, and it does what is needed next. The icon badge is `reward` when the player has to do something, and stone (`#EAE6DC`) when the notice only informs.
  - **Stops** use the Stops line.

| Now row notice | Title | Text | CTA |
|---|---|---|---|
| No location permission | See the stops around you | This is central Helsinki. With your location, the map starts where you are. | Allow location |
| Location off | Location is off | Turn it on to see stops around you and to start a journey. | Turn on location |
| Precise location, after Start | Precise location needed | Without it we can't tell which tram or bus you're on. | Allow precise location |
| Could not start | The journey couldn't start | Something went wrong on our side. Please try again. | Try again |
| Phone full | Your phone is full | HelStop saves your journey as you ride. Free up some space, then try again. | Try again |
| Outside the HSL area | You're outside the HSL area | Look around Helsinki for now. Journeys count once you're inside. | Start journey, as a `surface` button |

- Only one notice is in the Now row. Missing permission and location off come first, then the answer to a tap on **Start**, then outside the HSL area.
- A notice that answers a tap on **Start** can be closed, which brings back the goal and **Start journey**. The others go away when their cause does. A selected stop covers any of them, and the CTA stays the same.
- **Phone full** is only for a phone that reports full storage. Every other failed start is **Could not start**.

| Stops line | Title | Text | Action |
|---|---|---|---|
| City Preview | *12 stops in central Helsinki* | — | — |
| Saved stops | *12 stops nearby* | Offline | Refresh |
| Refresh failed | *12 stops nearby* | Still offline | Try again |
| Loading, with no stops to show yet | Loading stops… | — | — |
| No stops could be loaded | Can't load stops | Check your internet connection. | Try again |
| None nearby | No stops nearby | There are no HSL stops close to you. | Try again |
| None for the selected mode | *No ferry stops nearby* | Other stops are close by. | Show all |

- **Offline** takes the place of the *new* pill. With no stops to list, the line has no arrow and the panel does not open.
- Notices never name the cause in technical words, such as an API key or a rate limit. When the internet is not the problem, the text of **Can't load stops** is *"Something went wrong on our side."*
- **Large text**: above a font scale of `1.3`, the ring, badges, and icons in the Now row go away, and their numbers become text (*5 of 8 · +40 XP*). In the Stops line, the status and its action move below the title. The text is never shortened. At the top, the Level & XP Pill has only *LV 7* and its bar, so that the Territory Pill has room. The name of the Territory may still be shortened, but never its counts.
- **Scope boundary**: No route planning, departure boards, or visible live vehicles.

### 7.2 Journey in Progress (*Calm & Glanceable*)
- An ongoing live journey is shown on Explore, not on a separate screen (`docs/adr/0004-ride-based-journeys.md`). The map stays, and the **Journey Strip** takes the place of the Explore Panel.
- **Journey Strip**: one full-width bar on top of the bottom bar, the same on Explore, Journeys, and Profile. It has a `1.5dp` ink top border and changes its content with the state of the journey. States never stack on top of each other.
  - While riding, a `4.5dp` edge in the color of the transport mode runs along the top. It is `surfaceSubtle` when no ride is known. Strips that need the player are `rewardSoft` without an edge.
  - Collapsed, it is one row: a `44dp` route badge, a line with the pulsing `live` dot, vehicle, and elapsed time (`labelMedium`, `tnum`), and the next stop (`titleLarge`). The ride comes first and the timer stays small.
  - Its arrow expands it to a line with the stops passed and the next one, and a full-width **Finish journey**.
- **Finish** follows the ride:
  - While riding, it is a quiet secondary button in the expanded strip.
  - Between stops, it asks first, because the ride would not count (*"Still on tram 3?"*): **Finish anyway** and **Keep riding**.
  - After getting off, the strip opens by itself with a primary **Finish and see rewards**, and says that the journey also ends by itself after about 15 minutes.
- **Buttons**: when the player has a choice to make, its buttons have equal size. **Finish** never sits among the answers to a question.

| State | Title | Supporting text | Actions |
|---|---|---|---|
| Looking | Looking for your ride | Board any HSL vehicle | Arrow |
| Riding | Next stop, such as *Kaisaniemenkatu* | *Tram 3 · 2:11 · next stop* | Arrow |
| On your ride, after "Not sure" | On your ride | Mode when it is known, and that shared stops count | Arrow |
| Offline | Recording offline | *Tram 3 · 2:11 · no internet* | Arrow |
| Got off | *Tram 3 counts · 3 stops* | Or board again. Ends by itself after ~15 min. | Finish and see rewards |
| Finish early | Still on tram 3? | You're between stops. Finish now and this ride won't count. | Finish anyway, Keep riding |
| Vehicle question | Which tram are you on? | Your answer decides which stops count. | One for each choice, Not sure |
| Question before the reveal | Which tram were you on? | Answer to see your rewards. | One for each choice, Not sure |
| Location off | Location is off | We can't see your ride without it. | Finish, Turn on |
| Location not allowed | Location is off | We can't see your ride without it. | Finish, Allow location |
| Only approximate location | Precise location is off | We can't see your ride without it. | Finish, Allow precise location |
| Checking | Checking your rides | You can close the app. We'll tell you. | — |
| Waiting for internet | Waiting for internet | We'll check your offline stops for up to 24 hours. You can close the app. | — |
| Rewards ready, on Journeys and Profile | Your rewards are ready | See them on your map. | See rewards |
| Nothing counted | This one didn't count | The reason, and that nothing was saved | Back to map |

- **Vehicle question**: It replaces the ride in the strip until it is answered, on every tab, so the player can answer without leaving the screen. **Finish** comes back after the answer, and "Not sure" is always one tap away. Two short choices sit side by side with their route badge. Longer ones, or more than two, are stacked. "Not sure" is centered below them.
  - A choice names every route behind it (*"Tram 4 or 7"*). When two choices have the same route, they also name the last stop, and the first one if needed (*"Tram 4 · to Katajanokka"*). The choices keep their order, so that none moves under the finger. The latest **Ride** is asked about first.
  - The notification has room for the two best choices and "Not sure". When there are more, it says so and opens the app. Its small buttons cut off the end, so they start with the stop (*"To Katajanokka · tram 4"*).
- **On Journeys and Profile**: The app never leaves the tab by itself. Rewards and **Nothing counted** need the map, so their buttons there are **See rewards** and **See why**, and open Explore. On Explore, the rewards open by themselves. The notification also opens them there.
- **Large text**: Above a font scale of `1.3`, side-by-side buttons are stacked and the supporting text can wrap. The strip scrolls when it does not fit above the bottom bar.

### 7.3 Rewards (*Celebration Peak*)
- Rewards are shown on Explore, not on a separate screen. The map stays, and the **Reward Panel** takes the place of the **Journey Strip**. **Done** turns it into the **Explore Panel**, which shows the next goal. A player who leaves without **Done** finds the rewards on Explore again.
- **Map**: fits the whole path between the HUD and the panel. The path is drawn in `live`. Each new stop pops in larger, with a gold glow and a label with its name. Stops the player already knew are small and have no label. A Territory that was explored or claimed on this journey lights up in gold.
- **HUD**: the Level & XP Pill and the Territory Pill count up to their new values. The Territory Pill shows the Territory that was claimed or explored, or else the one with the most new stops. The filter chips and the Recenter FAB are hidden until **Done**.
- **Reward Panel**: `surface`, with the same top edge as the Explore Panel but no drag pill. It has three parts:
  1. **Header**: what happened (`headlineSmall`) and the XP (`displaySmall`, `tnum`). A new level is the title, and the number of new stops moves to the line below it.
  2. **Reward rows**: a `48dp` badge, a title, what it is, and a Gold XP pill. With nothing more than stops, there are no rows. The order is Territories, Achievements, Challenges, then rides that did not count. Two or more Challenges share one row. The Achievement for exploring or claiming a Territory is the Territory's row, not a second one.
  3. **Done**, as the primary CTA. It is there from the start.
- The rows always add up: the XP in the header is `10 XP` for each new stop, or `5 XP` for a journey without one, plus the rows.
- The panel takes at most 60% of the screen. Longer lists scroll between the header and **Done**, which stay in place, and the last visible row is cut in half to show that there is more.

| State | Title | Supporting text | Actions |
|---|---|---|---|
| New stops | *2 new stops* | *Tram 3 · 3 stops in all* | Done |
| New level | *Level 4!* | *3 new stops · tram 3* | Done |
| Nothing new | No new stops this time | You knew all 3. Riding still counts. | Done |
| Loading | Adding up your journey… | — | Done |
| Could not show | Your journey is saved | We couldn't show what you earned. The stops and XP are already yours. | Try again, Done |

- **Loading** is shown only after `300ms`, so it does not flash. The path is already on the map.
- **A ride that did not count** has its own row with a stone badge and no XP pill: *Bus 24 didn't count*, or *One ride didn't count* when the vehicle is not known. The text gives the reason. **Nothing counted** in the Journey Strip uses the same reasons.

| Why | Text |
|---|---|
| No HSL vehicle matched | No HSL vehicle moved along with you. |
| Never matched while online | You were offline, so we couldn't tell which vehicle it was. |
| Left between stops | We lost the bus between two stops. |
| Not clearly on board | It was too slow to tell if you were on board. |
| No later stop | You didn't reach another stop with it. |
| Finished on board | You finished while the bus was between stops. |
| Offline part not confirmed | We couldn't check the part you rode offline. |
| Trip not in the timetable | HSL's timetable doesn't list its stops. |
| Mock location | Your phone was using a mock location. |
| Several vehicles without a shared stop | We couldn't tell which vehicle it was. |

- **Large text**: above a font scale of `1.3`, the XP moves below the title, and the rows lose their badge. Their XP moves below the text.

### 7.4 Profile (*What It Adds Up To*)
Journeys says what happened, one ride at a time. Profile says what all of it adds up to. One scrolling page, in this order:

1. **Level**: a `64dp` `reward` circle with the level, *150 XP to level 9*, and a bar. Below it, the numbers of stops, journeys, and XP. There is no card around it.
2. **Territories**: two columns of cards, one for each Territory. This is the only place on the page that names them. Exploring and claiming a Territory are Achievements too, but the change of its card shows them, so they are not listed again.
3. **Achievements**: one row for each that is not about a Territory: a round badge, what it takes, and its XP or the count so far (*22 of 25*).
4. **Stops by mode**: a bar in the mode color for Metro, Tram, Commuter rail, and Ferry. Bus has no Mode Stop Catalog, so it has no bar.
5. **App**: see below.

**Territory card**: a line drawing of something the Territory is known for, its name, and where the player stands. The colors are those of the map (§5): gold in progress, green when claimed.

| Territory | Card | Text |
|---|---|---|
| No stops yet | Dashed `undiscoveredPin` border, no fill, `inkMuted` drawing | *3 stops to go* |
| Some stops | `rewardSoft` with a dashed ink border | *1 stop to go* |
| Explored | `rewardSoft` with a `1.5dp` ink border | *Explored 6 Dec* |
| Claimed | `action` with `onAction` text, `1.5dp` ink border, and `3dp` lip | *Claimed 11 Dec* |

- **Order**: claimed, explored, and then the others by the fewest stops to go, so the closest one comes first.
- **Words**: the app says *Territory*, *explored*, and *claimed*. The cards may look like stamps, but the app has no such word.
- A new Territory needs a drawing. Until it has one, its card uses the map icon.

**Territory sheet**: a tap on a card opens it over the page, with **Close**.
- The drawing, the name, and the places in it. A bar up to the Territory Claim with a mark for the Milestone, each with its date or its number of stops. Then what comes next: *2 more stops until claimed · +100 XP*.
- **Found stops**, newest first, each with the day it was discovered. A tap opens the journey that discovered it (§7.5). Back returns to the sheet.
- **See it on the map** opens Explore at the Territory.

**App** is a flat list of rows at the end:
- **Send crash and problem reports**, with a switch. Turning it off takes one tap. Turning it on opens the question below, because a player has to know what they agree to. A build that cannot send reports does not have this row or the next one.
- **What the reports contain** opens a page with the same switch, the same five points as the question, **Read the privacy notice**, and the ID of the reports, if there is one. The ID can be selected.
- **Map and data credits** opens a page that credits Digitransit, HSL (CC BY 4.0), OpenFreeMap, OpenMapTiles, and OpenStreetMap contributors (ODbL), each with a link, and names MapLibre. The row and the page say when the stops were last updated, or the date of the stops that came with the app.
- **Reset all progress** opens a dialog (§3). It is there only after the first journey.

| State | Title | Supporting text | Actions |
|---|---|---|---|
| No journeys | — | *Ride somewhere to explore your first one*, under **Territories** | Go to Explore |
| Loading | — | Stone shapes in place of the level and the cards, after `300ms`. **App** is there at once | — |
| Could not load | Your progress didn't load | If it keeps happening, restart the app. | Try again. **App** stays, so reports can always be turned off |
| Reset? | Reset all progress? | *You will lose 14 journeys, 22 stops, and 950 XP. This cannot be undone.* | Keep my progress, Delete everything |
| Resetting | — | The row says *Resetting…* and cannot be tapped | — |
| Could not reset | — | *Nothing was deleted. Please try again.*, in the row | Reset all progress |
| Yes was not saved | — | *Your choice wasn't saved, so reports stay off.*, below the switch | Try again |
| No was not saved | — | *Reports are off, but this wasn't saved. They can turn on again when the app restarts.*, below the switch | Try again |
| No browser | — | *No app on this phone can open this link.*, below the link | — |

**Crash and problem reports: the question**
- A full screen before the app opens for the first time, and again after a year or when the notice covers something new. Nothing is switched on beforehand, and nothing is sent before the answer.
- *Send crash and problem reports?*, five short points with a heading each, and **Read the privacy notice**: what they are for, what is sent, what is never sent, who gets them, and that it is the player's choice. None of the five may be left out. The text is in `DiagnosticsNotice.kt`, and `docs/privacy/diagnostics.md` says when it may change.
- **Don't send** and **Send reports** are both secondary buttons, equal in size and always visible below the text. Neither may look like the recommended one.
- From Profile it is the same screen with **Close**, which leaves reports off.

**Privacy notice**: a full screen over the question or the page, with selectable text, a heading for each section, and **Close** always visible at the bottom.

- **Large text**: above a font scale of `1.3`, cards are in one column, rows lose their badge, and their XP or count moves below the text. The two answers stand below each other, still equal in size.

### 7.5 Journeys (*Logbook*)
The tab says what the player rode and what they found. It has two screens: **Journeys**, and **Journey Details** for one of them.

**Journeys**
- A flat list, newest first, under a label for each month. There are no cards.
- **Row**: a `44dp` route badge, the first and last stop, the date and the number of stops, what the journey found, and a Gold XP pill. The whole row opens the details.
- **Route badge**: the route name on its mode color. It shows what is known:

| Journey | Badge |
|---|---|
| One ride | Its route, such as *3* |
| Two rides | Two small badges, in order |
| More rides | The first route and the number of others, such as *+2* |
| Mode known, vehicle not | *?* on the mode color |
| No mode known, or no rides saved | A path icon on `surfaceSubtle` |

- **What it found**: the new stops and the biggest other reward, in `actionOnSoft`: *4 new stops · Kallio & Sörnäinen explored*. The order is Territory claimed, Territory explored, Achievement, Challenge. A journey without any of these has no such line.
- No **Start journey** action: journeys start on Explore. An empty list leads there.

**Journey Details**
- A full screen without the bottom bar. An edge-to-edge map with the path and the stops, zoomed to fit, takes the top `300dp`. The rest scrolls below it. **Close** floats on the map.
- **Header**: first and last stop, date, time, and duration, and the XP.
- **What it gave**: one line for each reward with its XP, in the order of the Reward Panel (§7.3). It adds up to the XP in the header. It is left out when new stops are the only reward, because the header and the line below already say it. A line about a Territory has an arrow and opens its sheet on Profile (§7.4). Back returns to the journey.
- **Line**: rides and stops are one list, so no stop is named twice without a reason. Each ride has its route badge and name, and then its stops with times along a line in its mode color. New stops have a larger gold dot and a **New** pill. Between two rides, the line stops and says how long the change took.
- A ride on an unknown vehicle is called *Tram, not sure which*, or *Vehicle not known*. Journeys without saved rides have one `undiscoveredPin` line without a badge.
- On the map, the path uses the same colors as the line, and new stops have the same gold dot.

| State | Title | Supporting text | Actions |
|---|---|---|---|
| No journeys | Your first journey goes here | Each one keeps its rides, its stops, and what you found. | Go to Explore |
| Loading | — | Stone shapes in place of rows | — |
| Could not load | Your journeys didn't load | If it keeps happening, restart the app. | Try again |
| Details, loading | — | Stone shapes in place of the text, on an empty map | Close |
| Details, could not load | This journey didn't load | If it keeps happening, restart the app. | Try again, Close |

- **Loading** is shown only after `300ms`, so it does not flash.
- **Large text**: above a font scale of `1.3`, rows lose their badge, and the XP moves below the text. In the details, the XP moves below the title, and the times move below the stop names.

---

## 8. Engineering Guardrails

To keep the codebase aligned with `DESIGN.md` as features are built:

1. **Single source of color truth**: `DesignTokenGuardrailTest` enforces zero raw `Color(0x...)` literals outside `:core:designsystem` (and approved cartography palette mirror in `:core:maps`), and zero `secondaryContainer` / `tertiaryContainer` usage in `:feature:*` and `:app`.
2. **Automated contrast contract**: `HelStopColorContractTest` asserts exact hex tokens and WCAG 2.1 contrast ratios for all text, CTA, mode-pill, reward-pill, and map-pin pairs.
3. **Accessibility**: Minimum `48dp x 48dp` touch targets (`HelStopDimens.MinTouchTarget`), single-line ellipsized Helsinki stop names where appropriate, full Reduced Motion support, and semantic content descriptions for mode badges and discovery states.
4. **State completeness**: Every screen visually verifies success, loading, empty, permission-denied, provider-disabled, and network-error states on compact phone layouts.
