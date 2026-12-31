# HelStop Design Contract — Helsinki Street Tactile

This document is the authoritative visual, cartographic, typographic, and motion contract for **HelStop**. It replaces the earlier **Nordic Slate & Baltic Mist** monochrome direction.

Figma source (v2 — Helsinki Street Tactile): https://www.figma.com/design/WmgAH1wW6CNvrcdK0tjUse?node-id=62-2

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
| `reward` | `#FFB800` | `#14191F` | lip `#CC9300`, soft `#FFF3CC`, onSoft `#7A5200` | XP pills (`+10 XP`), Level HUD badge, progress glow, achievement stamps | `10.19:1` solid / `6.24:1` soft / `6.29:1` on canvas |
| `live` | `#D93829` | `#FFFFFF` | lip `#A8261B`, soft `#FCE5E3`, onSoft `#A32217` | Pulsing ongoing-journey dot and badge, Finish/destructive emphasis | `4.62:1` solid / `6.24:1` soft |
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
- **Floating Map Cards (Challenge card, Level HUD pill, Stop callout)**:
  - `surface` (`#FFFFFF`) fill, `1.5dp` `borderStrong` outline, crisp `3dp` bottom offset shadow (`borderStrong` at `100%` or `85%` alpha for poster crispness — no muddy large blur halos).
- **Quiet In-Sheet / In-Screen Content**:
  - Inside the Nearby sheet and Profile lists, do **not** nest bordered cards. Use full-width `HelStopListRow` items separated by `1dp` `hairline` (`#D4CFC4`) dividers so lists scan cleanly and stay calm.
- **Bottom Navigation Bar (`Explore`, `Journeys`, `Profile`)**:
  - `surface` (`#FFFFFF`) background with a crisp `1.5dp` `borderStrong` top border.
  - Active tab sits inside a tactile pill (`actionSoft` fill + `1.5dp` `borderStrong` outline, `actionOnSoft` icon and bold label); inactive tabs use `inkMuted`.
  - With large text (font scale above `1.15`), the label moves below the icon and the pill becomes an `18dp` rounded rectangle. On the narrowest screens (`320dp`) it also shrinks slightly instead of being cut off.

---

## 4. Typography

Replace generic system `SansSerif` with two bundled geometric/humanist fonts (stored in `:core:designsystem` `res/font/`):

- **Display / Urban Signage (`Space Grotesk`)**: Used for `displaySmall`, `headlineSmall`, `titleLarge`, `titleMedium`, `labelLarge`, level numbers, XP pills, stop titles, and achievement stamp labels. Gives crisp transit-board character.
- **Body / Readable UI (`Plus Jakarta Sans`)**: Used for `titleSmall`, `bodyLarge`, `bodyMedium`, `bodySmall`, `labelMedium`, and `labelSmall` (list subtitles, descriptions, helper copy, metadata).
- **Mandatory Tabular Numerals (`tnum`)**: Every timer, XP counter, distance, stop ratio, and level metric uses `fontFeatureSettings = "tnum"` (`HelStopTabularText` / `.tabularNums()`).

| Role | Font Family | Weight | Size / Line Height | Tracking | Usage |
|---|---|---|---|---|---|
| `displaySmall` | Space Grotesk | Bold (700) | `30sp / 34sp` | `-0.025em` | Reveal XP total, live timer, hero level number (`tnum`) |
| `headlineSmall` | Space Grotesk | Bold (700) | `22sp / 27sp` | `-0.02em` | Screen titles, achievement unlock title |
| `titleLarge` | Space Grotesk | Bold (700) | `18sp / 24sp` | `-0.015em` | Sheet headers, Challenge headline, stop callout title |
| `titleMedium` | Space Grotesk | Bold (700) | `16sp / 22sp` | `-0.01em` | Card titles, mode mastery headings |
| `titleSmall` | Plus Jakarta Sans | SemiBold (600) | `14sp / 20sp` | `0em` | List row titles (single-line ellipsized) |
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
  - In Journey Details and on the Journey Replay Map (§7.3), drawn with a `2dp` `#FFFFFF` / `#14191F` casing underneath a bold `4dp` `action` (`#008552`) core line for every journey, because older journeys do not record which mode was ridden (`LineCap.Round`, `LineJoin.Round`).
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
   - *Beat 1 (`0–550ms`)*: Animated path polyline draws along the completed journey path on the mini-map.
   - *Beat 2 (`450–950ms`)*: Newly discovered stops pop in along the path (`stagger = 80ms`, bouncy spring `dampingRatio = 0.48f, stiffness = 420f`) with expanding color halo ripples.
   - *Beat 3 (`900–1300ms`)*: Territory progress pill slides & pops in, with a stronger burst when a Milestone or Claim is reached.
   - *Beat 4 (`1200–1750ms`)*: Gold XP counter rolls up (`tnum`) while the Level XP bar fills smoothly with a traveling highlight sweep.
   - *Beat 5 (`1700–2200ms`, if unlocked)*: Achievement badge stamps down (`scale 1.6f -> 1.0f`, `dampingRatio = 0.45f`) with a pure-Compose `Canvas` radial confetti/spark burst in HSL mode & gold colors.
   - *Beat 6*: Next Suggested Challenge card slides up cleanly.
   - *Skip rule*: Tapping anywhere during Beats 1–5 immediately snaps to the completed summary state.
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
  - Horizontally scrollable **HSL Mode Filter Chips** (`All`, `Metro`, `Tram`, `Bus`, `Rail`, `Ferry`) — inactive chips are crisp `surface` with ink border; active chip fills with that mode's HSL color + tactile lip.
- **Bottom Stage** (floating cleanly above the peeked Nearby sheet):
  - **Suggested Challenge Card**: Crisp white floating card with `1.5dp` ink border, left vertical HSL mode-color stripe, concise mission copy (e.g., *"Discover 1 Tram stop nearby"*), and a Gold `+50 XP` pill.
  - **Start Journey CTA**: Full-width tactile **Tram Green (`#008552`)** button with `3dp` `#006B42` bottom lip and crisp `#14191F` outline.
  - **Recenter FAB**: Compact tactile square/circle map button (`surface` fill, `1.5dp` ink border).
- **Nearby Sheet (Peek -> Expand)**:
  - Warm concrete/white sheet (`24dp` top corners, `1.5dp` ink top border, chunky drag pill).
  - Always reaches the bottom bar. With no stops to list, it says why (loading, none nearby, none for the selected mode, or an error) and offers **Retry** or **Show all**. The map shows that message only while the sheet is hidden.
  - Full-width `HelStopListRow` stops with mode badge on the left and either a **Gold `+10 XP` pill** (undiscovered) or a **saturated mode check badge** (discovered) on the right.
- **Scope boundary**: No route planning, departure boards, or visible live vehicles.

### 7.2 Journey in Progress (*Calm & Glanceable*)
- An ongoing live journey is shown on Explore, not on a separate screen (`docs/adr/0004-ride-based-journeys.md`). The map stays, and the ticket card and Finish CTA replace the Bottom Stage and Nearby sheet.
- High-contrast **Live Transit Pass** ticket card (`surface`, `1.5dp` ink border) designed for minimal attention while riding:
  - Top row: Pulsing `live` coral dot (`#D93829`) + **LIVE** pill + mode icon when recognized.
  - Center: Large Space Grotesk tabular elapsed timer (`displaySmall`, `tnum`).
  - Lower row: Current ride and next stop (or a calm *"Looking for your ride"* state). After "Not sure": *"On your ride"*, with the mode when it is known.
- **Vehicle question**: A banner that stays until answered, with "Not sure" and one large choice for each group of vehicles that have made the same stops so far. A choice names every route behind it (*"Tram 4 or 7"*). When two choices have the same route, they also name the last stop, and the first one if needed (*"Tram 4 · to Katajanokka"*). The choices keep their order, so that none moves under the finger. The latest **Ride** is asked about first. The notification has room for the two best choices and "Not sure". When there are more, it says so and opens the app. Its small buttons cut off the end, so they start with the stop (*"To Katajanokka · tram 4"*).
- **On Journeys and Profile**: A compact `rewardSoft` bar above the bottom bar says that a vehicle question is open (**Answer**) or that no ride was verified (**See why**). Its button opens Explore, which has the choices, the path, and the reasons. The app never leaves the tab by itself for these.
- Bottom anchor: Prominent tactile **Finish Journey** CTA.

### 7.3 Journey Results / Reveal (*Celebration Peak*)
- Warm `canvas` stage with subtle gold highlight header.
- Top: Compact non-scrollable **Journey Replay Map** animating the recorded path and stop pop-ins.
- Middle: Staggered discovery summary rows (new stops and stations with their HSL mode pills, then Territory progress) + rolling **Gold XP earned** bar and level-up progress.
- Unlocks: Stamp-style **Achievement Cards** (bold ink border, gold ribbon/icon, Canvas burst on reveal).
- Footer: **Next Suggested Challenge** invite card + tactile **Done / Back to Map** CTA. Always skippable with a tap.

### 7.4 Profile (*Helsinki Explorer Passport*)
- **Explorer Header Card**: Bold Level emblem (`reward` Gold shield/circle with ink outline), player level, total XP, and tactile progress bar to next level.
- **Network Discovery Summary**: Clean 2x2 metric strip (Unique Stops, Territories Explored, Territories Claimed, Journeys — all `tnum` Space Grotesk).
- **HSL Mode Mastery**: Four horizontal bars colored in authentic Metro Orange, Tram Green, Rail Violet, and Ferry Cyan showing Mode Stop Catalog progress. Bus has no catalog, so it has no bar.
- **Achievement Stamps**: 2-column collectible stamp grid for the starter achievements listed in `FIRST_PLAYABLE.md` (locked stamps appear embossed in `surfaceSubtle` + `inkMuted`; unlocked stamps pop in full color + Gold/ink border).
- **Data & map credits**: Quiet hairline-separated attribution list crediting Digitransit, HSL (CC BY 4.0, with the date and time transit data was last received or bundled snapshot timestamp), OpenFreeMap, OpenMapTiles, OpenStreetMap contributors (ODbL), and MapLibre.
- **Reset all progress**: Secondary action at the end of the screen, always behind a confirmation dialog.

### 7.5 Journeys (*Journey History*)
- Clean `HelStopListRow` list (no nested cards), newest first, with date, stop count, and XP earned. There are no mode tags, because older journeys do not record which mode was ridden.
- Tapping a row opens **Journey Details**: an edge-to-edge map with the journey's trail and stops, zoomed to fit, above a scrollable list with the date, duration, XP earned, rides with their mode pill and times, and every stop with its time. Journeys without saved rides leave out the rides section.
- No **Start journey** action: journeys start on Explore, and an empty history says so.

---

## 8. Engineering Guardrails

To keep the codebase aligned with `DESIGN.md` as features are built:

1. **Single source of color truth**: `DesignTokenGuardrailTest` enforces zero raw `Color(0x...)` literals outside `:core:designsystem` (and approved cartography palette mirror in `:core:maps`), and zero `secondaryContainer` / `tertiaryContainer` usage in `:feature:*` and `:app`.
2. **Automated contrast contract**: `HelStopColorContractTest` asserts exact hex tokens and WCAG 2.1 contrast ratios for all text, CTA, mode-pill, reward-pill, and map-pin pairs.
3. **Accessibility**: Minimum `48dp x 48dp` touch targets (`HelStopDimens.MinTouchTarget`), single-line ellipsized Helsinki stop names where appropriate, full Reduced Motion support, and semantic content descriptions for mode badges and discovery states.
4. **State completeness**: Every screen visually verifies success, loading, empty, permission-denied, provider-disabled, and network-error states on compact phone layouts.
