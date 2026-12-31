# Core design system

Owns HelStop's custom **Helsinki Street Tactile** visual contract (`DESIGN.md` and Figma `v2 — Helsinki Street Tactile`, `node-id=62-2`), bundled typography, pure-Compose tactile motion, and reusable Street Tactile Compose primitives. It must not contain feature or transit-data behavior.

## Key exports

- **Theme & tokens (`HslNavTheme.kt`, `HslNavTypography.kt`, `HslNavDimens.kt`, `HslNavMotion.kt`)**:
  - Custom daylight `HslNavColors` (`HelsinkiStreetTactileColors`) provided via `LocalHslNavColors` and `HslNavTheme.colors` (structural neutrals & asphalt ink, Tram Green primary action, authentic HSL mode color triplets with mandatory on-fill contrast, Reward Gold, Live Coral, and hollow undiscovered pin neutral)
  - `HslNavColors.modeColors(mode)` resolves the `HslModeColorSpec` of a `:core:model` `TransitMode`
  - Bundled **Space Grotesk** + **Plus Jakarta Sans** (`res/font/`), `HslNavTypography`, `TextStyle.tabularNums()`, and `HslNavTabularText`
  - Tactile press/release/snappy spring specs and `rememberReducedMotionEnabled()`
- **Icons (`HslNavIcons.kt`)**: inlined MIT-licensed [Phosphor Icons](https://phosphoricons.com/) (Light weight) `ImageVector`s for the icons HelStop uses; features use `HslNavIcons.*` so the icon family stays isolated without pulling ~9,000 unused icon classes into builds.
- **Transport Mode presentation (`HslNavModePresentation.kt`)**: `TransitMode.compactLabel` ("Rail"), `TransitMode.fullLabel` ("Commuter Rail"), `HslNavModePill`, and `HslNavModeBadge`
- **Primitives (`HslNavSurfaces.kt`, `HslNavControls.kt`, `HslNavMapHud.kt`, `HslNavDialogs.kt`)**:
  - `HslNavSurfaceCard`, `HslNavChallengeCard`, `HslNavHairlineDivider`, `HslNavListRow`
  - `HslNavMapOverlayPill`, `HslNavMapIconButton`
  - `HslNavPrimaryButton` (`Action`, `Live` with `1.5.dp` ink outline and collapsing `3.dp` bottom lip), `HslNavSecondaryButton`, `HslNavFilterChip` (HSL mode-colored), `HslNavXpPill`, `HslNavProgressBar`
  - `HslNavConfirmationDialog` for actions that cannot be undone
- **Previews (`src/debug/.../HslNavComponentPreviews.kt`)**: all `@Preview`s live in the debug source set so `ui-tooling` never ships in release.
- **Compose tests (`src/androidTest/`)**: what the primitives do on a device: press and release, touch targets, semantics, and card layout
- **Automated verification (`src/test/`)**:
  - `HslNavColorContractTest`: exact hex tokens, custom color scheme bridge, bundled fonts, and WCAG 2.1 AA contrast ratios across all solid, soft, and ink pairs
  - `DesignTokenGuardrailTest`: rejects raw `Color(0x...)` literals outside `:core:designsystem` and `secondaryContainer`/`tertiaryContainer` in `:feature:*` / `:app`
