# Core design system

Owns HSLNav's locked **Direction A — Nordic Slate & Baltic Mist** visual contract (`DESIGN.md`), Material 3 conservative theme mapping, and reusable calm Compose primitives. It must not contain feature or transit-data behavior.

## Key exports

- **Theme & tokens (`HslNavTheme.kt`, `HslNavTypography.kt`, `HslNavDimens.kt`)**:
  - 15-token `HslNavColors` (`NordicSlateColors`) provided via `LocalHslNavColors` and `HslNavTheme.colors`
  - Conservative Material 3 `ColorScheme` mapping (`hslNavLightColorScheme`) with neutral `secondary`/`tertiary` slots and `surfaceTint = Color.Transparent`
  - `HslNavTypography`, `TextStyle.tabularNums()`, and `HslNavTabularText`
- **Primitives (`HslNavSurfaces.kt`, `HslNavControls.kt`, `HslNavMapChrome.kt`, `HslNavBottomBar.kt`, `HslNavIcons.kt`)**:
  - `HslNavSurfaceCard`, `HslNavHairlineDivider`, `HslNavListRow`
  - `HslNavBottomBar` (`Explore`, `Journeys`, `Profile` without M3 container pill)
  - `HslNavMapOverlayPill`, `HslNavLiveRecordingPill` (`8.dp` `#B54434` pulsing dot + `tnum` timer)
  - `HslNavProgressBar`, `HslNavCheckbox`, `HslNavPrimaryButton`, `HslNavSecondaryButton`, `HslNavFilterChip`
- **Automated verification (`src/test/`)**:
  - `HslNavColorContractTest`: exact 15-token hex values, conservative M3 mapping, and WCAG 2.1 contrast ratios (including OpenFreeMap `positron` land/water)
  - `DesignTokenGuardrailTest`: rejects raw `Color(0x...)` literals outside `:core:designsystem` and `secondaryContainer`/`tertiaryContainer` in `:feature:*`
