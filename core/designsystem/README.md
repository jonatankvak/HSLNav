# Core design system

Owns HelStop's custom **Helsinki Street Tactile** visual contract (`DESIGN.md` and the [HelStop Design System](https://design.penpot.app/?screen=workspace&team-id=f432ccc7-88a4-805f-8009-217af2ba1c56&file-id=f432ccc7-88a4-805f-8009-217dea1b9118&page-id=51be3c51-43df-80c3-8009-217dd550f3ba) file in Penpot), bundled typography, pure-Compose tactile motion, and reusable Street Tactile Compose primitives. It must not contain feature or transit-data behavior.

## Key exports

- **Theme & tokens (`HelStopTheme.kt`, `HelStopTypography.kt`, `HelStopDimens.kt`, `HelStopMotion.kt`)**:
  - Custom daylight `HelStopColors` (`HelsinkiStreetTactileColors`) provided via `LocalHelStopColors` and `HelStopTheme.colors` (structural neutrals & asphalt ink, Tram Green primary action, authentic HSL mode color triplets with mandatory on-fill contrast, Reward Gold, Live Coral, and hollow undiscovered pin neutral)
  - `HelStopColors.modeColors(mode)` resolves the `HslModeColorSpec` of a `:core:model` `TransitMode`
  - Bundled **Space Grotesk** + **Plus Jakarta Sans** (`res/font/`), `HelStopTypography`, `TextStyle.tabularNums()`, and `HelStopTabularText`
  - Tactile press/release/snappy spring specs and `rememberReducedMotionEnabled()`
- **Icons (`HelStopIcons.kt`)**: inlined MIT-licensed [Phosphor Icons](https://phosphoricons.com/) (Light weight) `ImageVector`s for the icons HelStop uses, and a few of its own; features use `HelStopIcons.*` so the icon family stays isolated without pulling ~9,000 unused icon classes into builds.
- **Line drawings (`HelStopLineDrawing.kt`)**: `helStopLineDrawing` builds a `48.dp` drawing in the style of the Territory cards from SVG path data
- **Loading and large text (`HelStopLoading.kt`, `HelStopLargeText.kt`)**: `HelStopStoneShape`, `rememberIsLoadingSlow()`, and `isLargeText()`, so every tab switches at the same moment and text size
- **Transport Mode presentation (`HelStopModePresentation.kt`)**: `TransitMode.compactLabel` ("Rail"), `TransitMode.fullLabel` ("Commuter Rail"), `HelStopModePill`, and `HelStopModeBadge`
- **Badges (`HelStopBadges.kt`)**: `HelStopRouteBadge` shows what is known about a ride: its route, *?* on the mode color, or a path icon. `HelStopTextBadge` and `HelStopIconBadge` are its siblings, neutral unless given colors. The `Glance` sizes of `HelStopBadgeSize` are for the Journey Strip
- **Primitives (`HelStopSurfaces.kt`, `HelStopControls.kt`, `HelStopMapHud.kt`, `HelStopSettingRows.kt`, `HelStopDialogs.kt`)**:
  - `HelStopSurfaceCard`, `HelStopChallengeCard`, `HelStopHairlineDivider`, `HelStopListRow`
  - `HelStopMapOverlayPill`, `HelStopMapIconButton`
  - `HelStopPrimaryButton` (`1.5.dp` ink outline and collapsing `3.dp` bottom lip, green or quiet `surface`), `HelStopSecondaryButton`, `HelStopFilterChip` (HSL mode-colored), `HelStopXpPill`, `HelStopProgressBar` (with an optional mark for a smaller goal on the way), `HelStopProgressRing`
  - `HelStopSettingRow` and `HelStopSwitchRow` for the app's own settings
  - `HelStopConfirmationDialog` for actions that cannot be undone
- **Previews (`src/debug/.../HelStopComponentPreviews.kt`)**: all `@Preview`s live in the debug source set so `ui-tooling` never ships in release.
- **Compose tests (`src/androidTest/`)**: what the primitives do on a device: press and release, touch targets, semantics, and card layout
- **Automated verification (`src/test/`)**:
  - `HelStopColorContractTest`: exact hex tokens, custom color scheme bridge, bundled fonts, and WCAG 2.1 AA contrast ratios across all solid, soft, and ink pairs
  - `DesignTokenGuardrailTest`: rejects raw `Color(0x...)` literals outside `:core:designsystem` and `secondaryContainer`/`tertiaryContainer` in `:feature:*` / `:app`
