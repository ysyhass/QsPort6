# QSPort6

QSPort6 gives One UI 9.0 (system B) the quick settings panel of One UI 6.x (system A). Scope: `com.android.systemui`.
Primary target: Samsung Galaxy S23, One UI 9.0 / Android 17. One UI 7 and 8 are experimental; One UI 6 and older are blocked
(see `OneUICompatibility`). Expect bugs and crashes. LSPosed is recommended over Vector because LSPosed has an automatic
safe mode when something breaks.

## Requirements
Android 9 or newer (minSdk 28) with LSPosed or Vector. Build with JDK 17. There are no runtime dependencies. The Xposed API is a compile-only stub.

## Build and install
```
./gradlew assembleDebug        # or assembleRelease
```
Install the APK, enable the module in LSPosed/Vector, select scope **System UI**, restart System UI (or reboot).
After updating the module restart System UI again. Delete the old project folder before unzipping a new version (old files can linger).

## What it does
**1. Resource layer** (`Replacements.java`, `app/src/main/res`, generated from the two SystemUI APKs)
Every resource that exists in both systems, belongs to the QS/notification families and differs is served from A at
runtime (`XResources.setReplacement`): 71 dimens (radii, sizes, text sizes), 59 day/night colors and 186 drawables
(tile icons, slider, buttons). The panel and the tile editor are always dark; they use the dark color of the notification cards but have their own color settings.

**2. Tile editor** (`TileEditorActivity`, `GridConfig`, `ConfigProvider`)
A port of the One UI 6 button editor. Open it with the **pencil button on the quick settings panel**: the shade closes and the editor
appears over a full-screen blur. Your buttons are above the divider and every other available System UI and app tile is below it
(side by side in landscape). Touch and hold to drag; dragging a new tile in adds it to System UI. Below the divider you also get tiles from installed apps. The pill at the top sets the grid
(3-5 columns, 2-4 rows). Open the quick settings panel once after a restart so the tile list can load.

**Volume panel**: One UI 6 slider sizes, corner radius and colors are applied. Layout and animations stay One UI 9.

**Notification shade**: notification icons are round, card text uses One UI 6 sizes, the time and date use the One UI 6 font, and the footer has a gear with Notification settings on the left and a small Clear pill on the right. Colors and behavior stay System UI's own.

**Android blur**: the app's Use Android blur switch replaces Samsung blur behind quick settings, notifications and the tile editor. The module records System UI's blur so the tile editor can match it.

**Volume panel animation**: a short settle animation when the volume panel opens.

**3. Legacy QS panel** (`QsPanelHook`, `LegacyPanel`, `Config.USE_LEGACY_PANEL`)
B draws its QS panel with Compose. The module skips it and puts a View-based panel in its place, laid out like the
One UI 6 separate-mode panel:
- edit / power / settings icons (Samsung `tw_ic_ab_*` icons)
- two wide tiles (Wi-Fi, Bluetooth), a card with the paged 4x3 labelled tile grid and page dots,
  a card with the brightness bar plus two mini tiles (Eye comfort shield, Dark mode), two wide tiles (Smart view, Device control)
- the brightness bar is SystemUI's own notification-panel `BrightnessBar` (Samsung slider, icons, and the dots menu for the
  brightness detail). The module creates a second instance with the constructor arguments captured from the original one
- grid tiles are B's own `SecQSTileView`s fed from `QSHostAdapter.getTiles()`. Wide and mini tiles are drawn by the module
  but forward taps / long presses to an invisible stock tile view, so they behave like stock tiles
- the two mini tiles share the row in proportion to their label width, so the row is filled and labels are not cut off
- the brightness bar has a fixed height (`sec_brightness_height`), like in the notification panel, so the mini tiles below it stay visible
- the small tiles card follows the order / hidden tiles / size set in the tile editor
- cards and wide tiles use the notification card color
- the panel only shows while the shade is expanded (follows the adapter's `_expansionFraction`)
- swipe up anywhere except the brightness slider goes back to the notification panel (`SecPanelSplitHelper.slide$1(1)`),
  or closes the shade when not in separate mode
- edit opens the module tile editor; power / settings call `QuickSettingSceneViewModel.launchPowerMenu / launchSettings`
- if the tiles never load or anything fails, the original Compose panel is left untouched

## Orientation and updates

- Portrait scrolls only with 4 tile rows. With fewer rows, spacing tightens so they fit.
- Landscape uses one row of tiles, can scroll, and puts edit, power and settings next to the battery icons.
- The app tells you when a newer GitHub release is available, shows the changelog of the installed or the new version, and sends one notification per new version when you open it.

## Companion app (MainActivity)
 
MainActivity is the launcher screen of the app (package com.qsport.oneui6qs). It hooks nothing and never runs inside System UI. It shows status, checks for updates and saves one setting. The screen is built in code: there is no layout XML, and the only string resource is app_name.
 
- **Module status:** reads the tile count and the last publish time from the qsport_config preferences. It shows Active in System UI once System UI has published tiles, and Waiting for System UI otherwise.
- **Device:** shows the One UI version and whether it is the primary target (One UI 9), experimental (One UI 7 and 8), or unsupported. The hooks run only on One UI 7 to 9.
- **Updates:** on resume, if no check has succeeded yet, it asks GitHub for the latest release (no token, no API). If a newer version exists it shows that version changelog and posts one notification per version. On Android 13 and later it asks for notification permission first. The download button opens the releases/latest page.
- **Use Android blur:** saves androidBlur in the config and notifies the config URI, so System UI applies the change.
- **Long press menu when collapsed:** off by default. When on, a long press on the quick tiles while the panel is collapsed opens their menu and expands the panel, which is the old behaviour. This does not work yet; see the changelog.
- **Tile editor card:** a text card explaining that the editor opens from the pencil button in quick settings. MainActivity does not start the editor itself.
- **Fixed text:** Getting started, What you get, the support notice and the version footer are plain strings in MainActivity.java.
 
Lifecycle: onCreate sets the status and navigation bar colours and hides the action bar. onResume rebuilds the whole screen, so the status is fresh after returning from the editor or LSPosed, and it starts the update check when needed.
 
Data: MainActivity reads and writes the qsport_config preferences directly, because it runs in the same process. It does not use ConfigProvider. System UI writes the tile list and the last publish time, and the app only reads them.
 
Gap: the What you get list does not mention the power menu restyle (AGENTS.md section 15, item 19).
 
## Icons

System UI icons are swapped for the bundled One UI icons (from oneui-icons) by name, see `IconPack`. Icons without a match, status bar level icons and icons drawn by other apps are unchanged. The panel and tile editor are always dark.

## Power menu

The power button opens One UI 9s own power menu, restyled: icons are One UI 6 squircles tinted with each action colour, and the side button settings pill uses One UI 6 sizes (180x36dp, 15sp text). Layout otherwise stays One UI 9.

## Configuration (`app/src/main/java/com/qsport/Config.java`, rebuild after changing)
- `APPLY_DIMENS / APPLY_COLORS / APPLY_DRAWABLES` resource layer switches
- `USE_LEGACY_PANEL` turn the custom panel off to get B's Compose panel back. This also turns off the blur, notification, volume and power menu tweaks, which are installed alongside it
- `PANEL_TOP_PADDING_DP` (fallback), `SIDE_MARGIN_DP`, `BOTTOM_PADDING_DP`, `GRID_*`,
  `WIDE_TILE_*`, `CARD_*` layout values
- `TOP_SPECS / MINI_SPECS / BOTTOM_SPECS` which tiles go in the wide / mini / bottom slots. Matched against the tile spec and
  label (lower-case, "contains"). Everything else goes into the grid

Columns and rows are set in the tile editor and stored by the app, so they are not in Config.java.

## Troubleshooting
LSPosed log lines start with `[QsPort]`:
- `panel hook installed`, `panel attached: wide=.. mini=.. bottom=.. grid=..` mean it is working
- `tile specs: ...` lists all tile spec names (use it to fix the slot keywords)
- `scene view model not captured` means edit / power / settings fall back to plain intents
- `native brightness bar unavailable, using fallback slider` means the stock BrightnessBar could not be created; a simple built-in slider is used
- `legacy panel failed, keeping Compose` gives the reason the stock panel is shown
- `config unavailable, using last one` / `publish tiles ...` means System UI could not reach the module's provider (the editor will show no tiles / not apply). Make sure the app is not put to sleep or force-stopped

## Known limitations
- Only the QS panel is ported in full. The date and buttons row, media player, detail panels and QQS row are still B's (only the clock and date get the One UI 6 font). The notification shade is restyled only where listed above.
- The brightness detail (dots menu) is opened by SystemUI's own bar. It may rely on the Compose panel and not show everything when the Compose panel is skipped.
- The fallback slider (only used if the stock bar fails) writes `screen_brightness` (0-255) directly and its dots open Display settings.
- Layout is tuned for 1080x2340 phones. Tablets and folds are not handled.
- Resources with orientation / size / language variants are left as B's.
- Debloated or modified SystemUI builds may lack some tiles or classes. The module logs and falls back where it can.
