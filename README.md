# QSPort6 (OneUI 6)

Gives One UI 9.0 (system B) the quick settings panel of One UI 6.x (system A). Scope: `com.android.systemui`.
Primary target: Samsung Galaxy S23, One UI 9.0 / Android 17. One UI 7 and 8 are experimental; One UI 6 and older are blocked
(see `OneUICompatibility`). Expect bugs and crashes. LSPosed is recommended over Vector because LSPosed has an automatic
safe mode when something breaks.

## Build and install
```
./gradlew assembleDebug        # or assembleRelease
```
Install the APK, enable the module in LSPosed/Vector, select scope **System UI**, restart System UI (or reboot).
After updating the module restart System UI again. Delete the old project folder before unzipping a new version (old files can linger).

## What it does
**1. Resource layer** (`Replacements.java`, `app/src/main/res`, generated from the two SystemUI APKs)
Every resource that exists in both systems, belongs to the QS/notification families and differs is served from A at
runtime (`XResources.setReplacement`): 47 dimens (radii, sizes, text sizes), 36 day/night colors and ~186 drawables
(tile icons, slider, buttons). Day/night follows the system theme.

**2. Legacy QS panel** (`QsPanelHook`, `LegacyPanel`, `Config.USE_LEGACY_PANEL`)
B draws its QS panel with Compose. The module skips it and puts a View-based panel in its place, laid out like the
One UI 6 separate-mode panel:
- edit / power / settings icons (Samsung `tw_ic_ab_*` icons)
- two wide tiles (Wi-Fi, Bluetooth), a card with the paged 4x3 labelled tile grid and page dots,
  a card with the brightness bar plus two mini tiles (Eye comfort shield, Dark mode), two wide tiles (Smart view, Device control)
- grid tiles are B's own `SecQSTileView`s fed from `QSHostAdapter.getTiles()`. Wide and mini tiles are drawn by the module
  but forward taps / long presses to an invisible stock tile view, so they behave like stock tiles
- cards and wide tiles use the notification card color
- the panel only shows while the shade is expanded (follows the adapter's `_expansionFraction`)
- swipe up anywhere except the brightness slider goes back to the notification panel (`SecPanelSplitHelper.slide$1(1)`),
  or closes the shade when not in separate mode
- edit / power / settings call `QuickSettingSceneViewModel.launchEditMode / launchPowerMenu / launchSettings`. Edit mode only
  exists in the Compose panel, so the Compose panel is shown until the shade closes
- if the tiles never load or anything fails, the original Compose panel is left untouched

## Configuration (`app/src/main/java/com/qsport/Config.java`, rebuild after changing)
- `APPLY_DIMENS / APPLY_COLORS / APPLY_DRAWABLES` resource layer switches
- `USE_LEGACY_PANEL` turn the custom panel off to get B's Compose panel back
- `PANEL_TOP_PADDING_DP` (fallback), `COLUMNS`, `ROWS_PER_PAGE`, `SIDE_MARGIN_DP`, `BOTTOM_PADDING_DP`, `GRID_*`,
  `WIDE_TILE_*`, `CARD_*` layout values
- `TOP_SPECS / MINI_SPECS / BOTTOM_SPECS` which tiles go in the wide / mini / bottom slots. Matched against the tile spec and
  label (lower-case, "contains"). Everything else goes into the grid

## Troubleshooting
LSPosed log lines start with `[QsPort]`:
- `panel hook installed`, `panel attached: wide=.. mini=.. bottom=.. grid=..` mean it is working
- `tile specs: ...` lists all tile spec names (use it to fix the slot keywords)
- `scene view model not captured` means edit / power / settings fall back to plain intents
- `legacy panel failed, keeping Compose` gives the reason the stock panel is shown

## Known limitations
- Only the QS panel is ported. The header, media player, detail panels and the QQS row are B's.
- The brightness slider writes `screen_brightness` (0-255) directly. No auto-brightness toggle or detail panel (the dots open Display settings).
- Layout is tuned for 1080x2340 phones in portrait. Tablets, fold and landscape are not handled.
- Resources with orientation / size / language variants are left as B's.
- Debloated or modified SystemUI builds may lack some tiles or classes. The module logs and falls back where it can.
