# AGENTS.md - QsPort6 deep reference

This is the full technical reference for the QsPort6 project. It was written by reading every Java source, the build and workflow files, the XML resource index, the Xposed API stubs, the README, the changelogs and the release notes in the repository (build output folders excluded). Nothing was compiled, installed or run while writing it, so build and runtime claims come from reading the source.

## 1. What the project is

QsPort6 is an LSPosed or Vector module (Xposed API) for Samsung One UI 9.0 on Android 17. It runs inside com.android.systemui and changes One UI 9 quick settings so they look and behave like One UI 6 (Android 14). It provides:
- the One UI 6 separate-mode quick settings panel: two wide tiles, a paged labelled tile grid, a brightness card with two mini tiles, and two bottom wide tiles,
- the One UI 6 tile button editor, opened from the pencil button on the panel,
- One UI 6 volume panel sizes, radii and colors,
- One UI 6 styling for parts of the notification shade,
- One UI 6 icons swapped in by name,
- an optional Android blur in place of Samsung blur.
- a One UI 6 power menu look: squircle icons tinted per action, and the One UI 6 side button settings pill.

The same APK also contains a companion app (package com.qsport.oneui6qs). The app is the module settings screen and hosts TileEditorActivity, which System UI starts. The app never runs inside System UI.

Primary target: Samsung Galaxy S23 (SM-S911U1) on One UI 9.0. One UI 7 and 8 are marked experimental. One UI 6 and older, and One UI 10 and newer, are refused at runtime (hooks run only on One UI 7, 8 and 9).

Version in the repository: 4.5.7 (versionName in app/build.gradle, top section of CHANGELOG.md; the v4.5.7 tag is created only at release). Upstream: https://github.com/ysyhass/QsPort6

## 2. Repository layout

Top level:
- README.md: user documentation (features, build, configuration switches, troubleshooting, limitations).
- CHANGELOG.md: notes for the current version. It is copied into the app assets at build time and shown in the app.
- OldChangelog.md: history from v4.30 to v4.5.2.
- PrepTalk.md: the owner release notes and a submission template. Owner-only, see section 16.
- Telegram.md: a Telegram submission entry template. Owner-only, do not modify or push.
- build.gradle, settings.gradle, gradle.properties, gradlew, gradle/wrapper/: build setup.
- app/: the Android application module (LSPosed module plus companion app).
- xposed-api/: a compile-only stub of the Xposed API (de.robv.android.xposed and android.content.res X classes). Methods return null or do nothing. The real implementation is supplied at runtime by LSPosed or Vector.
- .github/workflows/release.yml: tag-driven release build and GitHub release.
- .git: history with tags v4.3.0 to v4.5.7. v4.5.7 is tagged by the release (section 14).
- Signing material (qsport-release.jks, test-release.jks, keystore.base64) is no longer tracked and is not in the working tree. It is still in git history. See section 15, item 1.
- build/ and .gradle/: generated output, ignored when reading.
- .gemini/settings.json: tracked MCP filesystem server config for tooling. Not used by the build.

A .gitignore exists. Its release signing patterns (*.jks, *.keystore, keystore.base64) are active (section 15, item 1).

app/src/main/java/com/qsport/ contains 17 Java files:
- MainHook: Xposed entry point, resource replacement, compatibility gate.
- QsPanelHook: installs the System UI hooks for the custom panel.
- LegacyPanel: the custom quick settings panel (largest file, about 85 KB).
- TileEditorActivity: the tile editor screen (about 37 KB).
- GridConfig: the user layout model, saved as JSON.
- ConfigProvider: content provider bridge between the app and System UI.
- Config: compile-time switches and layout constants.
- Replacements: generated resource tables (dimensions, colors, drawables).
- IconPack: swaps System UI icons for the bundled One UI icons.
- BlurBridge: records and replays System UI blur, handles the Android blur switch, and adds the volume panel motion.
- NotificationPort: One UI 6 styling for the notification shade.
- PowerMenuPort: One UI 6 power menu restyle (squircle icons and side button settings pill), installed from QsPanelHook.install.
- MainActivity: the companion app main screen.
- UpdateChecker: checks GitHub for a newer release and fetches its changelog.
- OneUICompatibility: reads the One UI version and status.
- Ui: colors and view helpers for the app.
- Motion: the One UI animation curve and a pop-in animation.

app/src/main/res:
- values/: strings.xml (app_name only), styles.xml (TileEditorTheme), arrays.xml (xposed_scope), qs_colors.xml, volume_colors.xml, oui_colors.xml.
- values-night/: dark versions of the quick settings colors.
- drawable/: several hundred XML vector drawables and WEBP bitmaps. These include tile icons (qs_*_icon_on, _off and numbered animation frames), quick_panel_icon_* frames, sec_* slider and button shapes, the ic_oui_* One UI icons used by IconPack, and the launcher foreground.
- mipmap-anydpi-v26/ic_launcher.xml: adaptive launcher icon.

app/src/main/assets/xposed_init contains com.qsport.MainHook, the entry class LSPosed loads.

## 3. Build system

- Root build.gradle declares com.android.application and com.android.library at 8.5.2 with apply false.
- settings.gradle includes :app and :xposed-api. Repositories are google and mavenCentral, and project-level repositories are rejected.
- gradle.properties: JVM arguments -Xmx1536m, android.useAndroidX=false, android.nonTransitiveRClass=true, plus org.gradle.daemon, org.gradle.parallel, org.gradle.caching and org.gradle.vfs.watch.
- gradle/wrapper/gradle-wrapper.properties points at Gradle 9.8.0. An AGP 8.5.2 build with a Gradle 9.8.0 wrapper is an unusual pairing. If the build fails, check this pair first.
- app/build.gradle: namespace com.qsport, applicationId com.qsport.oneui6qs, compileSdk 34, minSdk 28, targetSdk 34, versionCode 2026121409, versionName 4.5.7, source and target Java 17. The release build has minifyEnabled false (no shrinking, no obfuscation). It has compileOnly project(:xposed-api) and no implementation dependencies. A task named copyChangelog copies CHANGELOG.md into build/changelogAssets, which is added as an assets source and runs before preBuild, so the app can show the changelog.
- xposed-api/build.gradle: an Android library with namespace de.robv.android.xposed.stub and minSdk 26.
- gradle/libs.versions.toml was removed. No version catalog is in use, so the libraries it used to list are not used anywhere.
- Build commands: ./gradlew assembleDebug for a test build, or assembleRelease for a signed build.

AndroidManifest.xml (app/src/main):
- Permissions: INTERNET (update check) and POST_NOTIFICATIONS (update notice).
- Meta-data: xposedmodule=true, xposeddescription, xposedminversion=93, xposedscope=@array/xposed_scope (which is com.android.systemui only).
- ConfigProvider: authority com.qsport.oneui6qs.config, exported true, no permission.
- TileEditorActivity: exported true, requires android.permission.STATUS_BAR_SERVICE (only system components can start it), empty taskAffinity, excludeFromRecents, theme TileEditorTheme (transparent window).
- MainActivity: the launcher activity.

## 4. Runtime architecture

There are two processes.
1. com.android.systemui, where the hooks run. Module code runs in System UI class loader. Everything System UI owns is reached by reflection, because those classes are not in the SDK.
2. com.qsport.oneui6qs, the module app. It stores settings and hosts TileEditorActivity. It never runs inside System UI.
They talk through ConfigProvider (section 9), a SharedPreferences file named qsport_config in the app private storage, and content change notifications.

Xposed entry point: MainHook implements IXposedHookZygoteInit, IXposedHookInitPackageResources and IXposedHookLoadPackage.
- initZygote: remembers the module path, which is needed to create XModuleResources.
- handleInitPackageResources, target com.android.systemui only:
  1. checkCompatibility: OneUICompatibility.getVersion must be 7, 8 or 9 (OneUICompatibility.isSupported). The result is cached. On failure it logs BLOCKED and does nothing else. The gate now matches getStatus, so One UI 10 and later are blocked too.
  2. Creates XModuleResources from the module path.
  3. APPLY_DIMENS: for each of the 71 rows in Replacements.DIMENS, calls setReplacement with a DimensionReplacement (value and unit). Exceptions are ignored.
  4. APPLY_COLORS: for each of the 59 names in Replacements.COLORS, forwards the module color of the same name (mod.fwd(id)) if the module has it.
  5. APPLY_DRAWABLES: the same for the 186 names in Replacements.DRAWABLES.
  It logs Applied with the dimens, colors and drawables counts.
- handleLoadPackage, target only:
  1. checkCompatibility again (cached).
  2. IconPack.install, always.
  3. QsPanelHook.install, only when Config.USE_LEGACY_PANEL is true. This also installs BlurBridge, the volume motion, NotificationPort, PowerMenuPort and the media devices fix, so setting USE_LEGACY_PANEL to false turns those off as well.
  4. Hooks Instrumentation.callApplicationOnCreate. For the System UI Application it registers ComponentCallbacks2, so onConfigurationChanged calls XModuleResources.updateConfiguration. That keeps forwarded resources in step with rotation and night mode.

QsPanelHook.install runs once. It returns early when the class loader is not System UI.
- Hooks constructors of QSHostAdapter (keeps the host object), SecPanelSplitHelper (keeps it for swipe back), BrightnessBar (captures constructor arguments so a second copy can be made, and keeps the stock instance in a WeakReference) and QuickSettingSceneViewModel (keeps it for the power and settings buttons).
- Hooks SecQSPanelResourceNormalPicker.getPanelWidth. On phones with a smallest width under 600 dp, in landscape, the panel uses the full screen width instead of a fraction.
- Hooks MediaDevicesBar.updateBarVisibility and inflateViews, forcing the Device control and Media output bar on under the brightness slider.
- Hooks SecQSPanelCompose.attachComposeView before the call. When QSHostAdapter has been captured, it builds a LegacyPanel over the compose root, records it per controller, calls setResult(null) to skip the Compose panel and starts it. If the panel cannot start within about 30 seconds, it runs the original attachComposeView with a bypass flag so the stock panel returns. onViewDetached stops the panel.
- Calls BlurBridge.install, BlurBridge.installVolumeMotion NotificationPort.install and PowerMenuPort.install.
- Logs panel hook installed, or the reason it failed.

IconPack.install hooks Resources.loadDrawable (all overloads) after the call. For drawables owned by System UI it swaps in the matching ic_oui_* icon (section 8). This one is installed even when the panel is off.

## 5. Resource layer

Replacements.java is generated by the author from two APKs: System_UI_14.apk (One UI 6, system A) and System_UI_17.apk (One UI 9, system B). Its header says do not edit by hand. The APKs are not in the repository. The project notes say they are kept on the developer machine. To regenerate, diff those two APKs again and rewrite the file.

Counts in Replacements.java, verified by counting lines: DIMENS has 71 entries, each {name, value, TypedValue unit}, mostly radii, sizes, paddings and text sizes. COLORS has 59 names. DRAWABLES has 186 names. The 316 data rows were counted in total.

Values come from module resources of the same name: values/qs_colors.xml, values-night/qs_colors.xml (same names, dark values), values/volume_colors.xml, values/oui_colors.xml and the drawable folder. Only names that exist in the module resources are forwarded. A missing name is skipped silently, and the logged counts show how many actually applied.

Config switches (Config.java, compile time, needs a rebuild): APPLY_DIMENS, APPLY_COLORS, APPLY_DRAWABLES, USE_LEGACY_PANEL.

## 6. The custom quick settings panel (LegacyPanel)

LegacyPanel is the largest class. It builds a View tree inside System UI own quick settings root FrameLayout, in place of the Compose panel. It reuses SystemUI classes through reflection: QSTile, QSTileView, SecQSTileView (the stock tile view, used for grid tiles), the QSTile Callback and State, QSHostAdapter getTiles and createTile, SecPanelSplitHelper slide, QuickSettingSceneViewModel launchPowerMenu and launchSettings, and the notification panel BrightnessBar.

Lifecycle:
- start(): installs a pre-draw listener (clockSizer) on the root, then runs a handler loop. Until the first build succeeds it retries every 500 ms, up to 60 times, and then gives up and restores Compose. After that it checks every 2 s whether the tile count changed and rebuilds when it did.
- attach(): builds the whole panel (steps below). It registers a ContentObserver on GridConfig.URI, and a change triggers a rebuild after 150 ms.
- detachViews(): stops listening to every tile, removes the callbacks, destroys the native brightness bar copy, removes the observers and removes the panel view.
- stop(): detaches, and resets the header shift.

Build steps in attach():
1. Loads the classes listed above.
2. Reads all tiles from the host, keeps the available ones and logs their specs as tile specs. Use that log to tune the keywords in Config.
3. Assigns tiles to slots by keyword, matched case-insensitively with contains against the spec and the label. Config.TOP_SPECS holds wifi and bt or bluetooth. MINI_SPECS holds eye comfort, dark, night and uimode. BOTTOM_SPECS holds smart view, mirror and cast, and device control or controls. If nothing matches the top slots, the first two tiles become the wide tiles.
4. Loads the user layout (GridConfig) from ConfigProvider. addMissingTiles adds any custom or stock tile the user placed in the editor to the System UI own tile list through host.changeTilesByUser. That writes to the real quick settings list, so the change persists.
5. schedulePublish sends the tile list (spec, label, base64 icon PNG) to the app through publishTiles, now and again after 2.5 s. The publish runs on its own thread (since v4.5.5), so the icon PNG conversion is off the main thread. collectExtraTiles runs once per process. It creates the stock tiles that are not on the panel with createTile, reads their label and icon, and destroys them. It also lists installed QS_TILE services (third-party tiles, spec custom(component)) with their icons. These become extra entries.
6. Sorts the grid pool with cfg.arrange and drops hidden tiles.
7. Builds the view tree. A column with top padding PANEL_TOP_PADDING_DP (112 dp fallback), then a header row of three icons (edit, power, settings), then a PanelScroll body containing the wide row, card 1 (paged grid), card 2 (brightness and mini tiles) and the bottom wide row.
8. Landscape: the grid is 7 columns by 1 row (Config.LAND_COLUMNS). The top row becomes four wide tiles in one row. The header icons move to a floating row to the right of the battery icons. Carrier and system icons are shifted to stay inside the side margins.
9. Portrait: rows come from cfg.rows (2 to 4). Cell height is GRID_CELL_HEIGHT_DP (86 dp) minus cellShrink. fitPortrait shrinks cells, by at most 14 dp, or trims the bottom padding when the cards would overflow. If it still cannot fit, the panel becomes scrollable (portraitOverflow).
10. Grid: TileGrid pages of cols times rows. Each cell is a stock SecQSTileView with labels shown and keeps its own stock long-click listener. gridTiles lists them, and the pre-draw hook sets setLongClickable to (expansion at least 0.5, or the switch on), so a collapsed long press does nothing when the switch is off. Pages sit in a Pager (horizontal scroll with fling snapping) with dots.
11. Brightness card: nativeBrightness creates a second instance of the notification BrightnessBar from the captured constructor arguments, inflates it into a holder, hides its own tile row, calls setExpanded(true) and setListening(true), and keeps its root view. matchSliderThickness sets the track height to the stock thickness, or to 26 dp plus 3. If the native bar cannot be built, buildBrightness uses a plain SeekBar with Samsung progress drawable. That one writes SCREEN_BRIGHTNESS and sets manual brightness mode, and its dots button opens Display settings.
12. Mini tiles are PillTile objects in a row. Their widths are weighted by the measured label width plus icon and padding, so labels are not cut off. If the label is not loaded yet, the weight is 120 dp (since 4.5.7); a weight of 1 squeezed the Dark mode pill to nothing.
13. Wide and mini tiles (PillTile) have a visual layer and an invisible stock SecQSTileView (attachNative), kept in nativeView. A tap on the icon toggles, through the native icon frame. A tap on the rest of a wide tile opens its menu when it has one. A long press on the icon long-clicks the native icon frame. A long press off the icon (offIcon, wide tiles only) calls nativeLongPress, which long-clicks nativeView, the stock tile view, so the stock listener opens the tile detail. The PillTile never calls the tile longClick method directly: for Wi-Fi that call runs WifiTile.handleLongClick with no intent and disconnects Wi-Fi (section 18). Before any of this, the collapsed gate runs: when expansion is below 0.5 and the switch is off, the press is ignored.
14. Callbacks: register creates a dynamic Proxy that implements QSTile.Callback. onStateChanged posts the state to the main thread and updates the view.
15. Going live: for each record it calls setListening(this, true), refreshState, then applies the current state.
16. It logs panel attached with wide, mini, bottom, grid and pages counts.

Header and expansion, run on each pre-draw of the panel root through clockSizer:
- matchClockToDate sets the header clock and date to 16 sp in the Samsung sec font (the One UI 6 look).
- NotificationPort.sweep restyles notification views, throttled to 250 ms (section 11).
- landscapeHeader handles the landscape shift and the floating icon row.
- fitPortrait: see step 9.
- fadeIcons fades the three header icons out while the card stack has scrolled under them, and back when clear.
- trackHeader aligns the panel top with the quick_qs_date_buttons header row and matches the icon row height, through a layout change listener.
- installExpansion reads SystemUI adapter field _expansionFraction, a flow, through reflection on every pre-draw. Alpha is (fraction minus 0.25) divided by 0.75, clamped. The column is invisible below about 0.01, so the panel only shows while the shade is open.

Gestures:
- SwipeCol intercepts an upward swipe, one that moves more than the touch slop and more than 1.2 times the horizontal distance, that does not start on the brightness slider. It only takes it when the panel is scrolled to the bottom or cannot scroll. On release after more than 48 dp, goToNotificationPanel calls SecPanelSplitHelper slide with argument 1 when separate mode is on and the panel is in the QS state. Otherwise it calls collapsePanels through the status bar service.
- PanelScroll scrolls vertically only in landscape, or in portrait when four rows are chosen or the panel overflows. Otherwise it stays put so the cards fit.
- Pager pages horizontally with fling. It hands the touch to the parent when the gesture is more horizontal than vertical.

Header buttons:
- Edit (tw_ic_ab_edit_mtrl) calls collapsePanels, then after 350 ms starts com.qsport.oneui6qs/.TileEditorActivity with NEW_TASK and CLEAR_TASK.
- Power (tw_ic_ab_power_mtrl) calls QuickSettingSceneViewModel launchPowerMenu.
- Settings (tw_ic_ab_setting_mtrl) calls launchSettings, with an ACTION_SETTINGS intent as fallback.

## 7. Tile editor (TileEditorActivity)

A port of the One UI 6 button editor (SecQSCustomizer). It lives in the module app and System UI shows it as an overlay.
- Window: transparent, blurred behind (section 10), and forced dark regardless of the system theme, through attachBaseContext night mode.
- Data: GridConfig from the prefs key config. Published tiles come from the prefs key tiles, a JSON array of spec, label, extra and a base64 icon PNG. They are arranged by the saved order, keeping hidden ones. A tile goes to the available sheet when it is hidden, or when it is extra and not yet in the order. Otherwise it goes to the active area.
- Save: save() writes order as the active specs followed by the available specs, and hidden as the available specs. It saves the config to prefs and notifies GridConfig.URI so System UI rebuilds at once. Every change saves immediately.
- Layout: a summary line, Touch and hold to move buttons. A grid pill shows columns times rows and opens a stepper dialog (Columns 3 to 5, Rows per page 2 to 4) that saves and refreshes. The active area is a paged grid using the saved grid size (in landscape, 4 columns by 2 rows per half). A 1 px divider. The Available buttons sheet, which always has two rows. Reset asks for confirmation and clears the order and hidden tiles but keeps the grid size. Done finishes the activity.
- Drag: a long press starts a drag with a 1.1 times shadow. ACTION_DRAG_LOCATION finds the zone under the finger, computes the index on the page, and moves the item in the list. Holding within 25 dp of a grid edge flips the page after 450 ms, then every 800 ms. finishDrag refreshes, restores the alpha and saves.
- TileGrid is a horizontal ViewGroup with velocity-based snapping.
- Updates: it observes GridConfig.TILES_URI and reloads when System UI publishes a new tile list, except while a drag is in progress.
- Blur: section 10.

## 8. Icons (IconPack)

Every loadDrawable result whose resource belongs to com.android.systemui is checked. Skipped: animated drawables whose names do not start with qs_ or quick_panel, so animations stay intact, and animation frames whose names end in an underscore and digits.

Name mapping (candidates): strips the prefixes ic_quick_panel_icon_, quick_panel_icon_, tw_ic_ab_, tw_ic_, ic_qs_, qs_, sec_ and ic_, and strips the _mtrl or _solid suffix. For the whole name it looks in an alias table of about thirty pairs, for example auto_rotate to rotate, battery_saver to save_battery, hotspot to mobile_hotspot, light_dark_theme to dark, nightlight to eye_comfort_shield, screen_record to video_capture, cast to smart_view, volume_ringer_mute to sound_mute. Off states try X_off first, then X. Results are cached per resource id, with an empty string for no match.

The replacement is a tinted copy of the module ic_oui_* drawable. The tint is the average color of the original drawable, measured by drawing the original into a 24 by 24 bitmap. Since v4.5.5 that colour is cached per resource id. The tinted copy is still rebuilt on each load. The icon is sized to the original intrinsic size through a LayerDrawable.

## 9. IPC and data contract

ConfigProvider (authority com.qsport.oneui6qs.config, exported, no permission) only supports call(). Every call is rejected unless the caller is this app or System UI (since v4.5.5).
- get returns a Bundle with json from the prefs config. Other callers get an empty Bundle.
- publishTiles, with an extras tiles string: accepted only when the caller is com.android.systemui. Stores the tiles prefs key and the tiles_at time, and notifies TILES_URI when the list changed.
- publishBlur, with an extras blur string: accepted only from System UI. Stores the blur prefs key.
Query, insert, update and delete return null or 0.

Preferences file qsport_config, MODE_PRIVATE in the module app:
- config: GridConfig JSON, {order: [spec], hidden: [spec], cols: 3 to 5 with default 4, rows: 2 to 4 with default 3, androidBlur: boolean, quickLongPressMenu: boolean with default false}.
- tiles: JSON array published by System UI, each {spec, label, icon as base64 PNG 72 px white, extra boolean}.
- tiles_at: epoch milliseconds of the last publish. MainActivity shows Active when the count is above zero and tiles_at is set.
- blur: JSON array of the recorded SemBlurInfo builder calls for the strongest panel blur. Each entry is [methodName, arg, ...], where int arguments are written as i followed by the value and float arguments as f followed by the value.
Preferences file updates, module app: the key notified holds the last version announced.

Content URIs: content://com.qsport.oneui6qs.config/config (GridConfig.URI, notified on every config change) and /tiles (TILES_URI, notified on publish).

Spec strings are SystemUI tile specs such as wifi, bt, eyecomfort, dark, smartview and devicecontrol, and custom(package/service) for third-party tiles, which are flattened ComponentNames. sameSpec compares custom tiles by ComponentName.

## 10. Blur (BlurBridge)

Samsung uses android.view.SemBlurInfo. BlurBridge does three things. First it hooks every setter of SemBlurInfo.Builder and records the calls for each builder instance. Second it watches the panel builder sources (SecPanelWindowBlurInteractor and SecQSNewBlurView getSemBlurInfoBuilder). When one of those builders is built, it stores its call list keyed by the result. Third it hooks View.semSetBlurInfo before the call. That publishes the call list of the strongest radius seen so far to the provider as publishBlur, at most every 10 s. When Use Android blur is on, it replaces the blur with a window background blur drawable made through reflection (createBackgroundBlurDrawable, radius capped at 150, color 0x40000000, corner radius copied). When cross-window blur is not available, that is API below 31 or disabled, it uses a plain SemBlurInfo with radius 120. It reads the switch from the provider at most every 2 s.

The tile editor replays the blur. With Samsung blur it uses applySamsungBlur, which skips the corner radius call. If nothing was recorded it falls back to the stock button editor preset (color curve preset 14 and radius 200). With Android blur it uses the window FLAG_BLUR_BEHIND with blur radius 100, and dims the window when the device cannot blur.

## 11. Notification shade styling (NotificationPort)

NotificationPort restyles parts of the notification shade and leaves behavior to System UI. Hooks: FooterView (onFinishInflate, updateColors, onConfigurationChanged), and the notification header and template view wrappers (onContentUpdated).
- Footer: hides the history button. Moves the settings and clear buttons into a plain LinearLayout tagged qsport_footer_row, with settings on the left and clear on the right. Settings gets the tw_ic_ab_setting_mtrl gear and the text Notification settings. Clear gets a 16 dp translucent rounded pill and the text Clear. Text is 13 sp.
- Shelf (NotificationShelf, styled during sweep even when hidden): settings and clear buttons at 12 sp, 24 dp high, with an outlined pill on clear.
- Rows (ExpandableNotificationRow, styled during sweep when visible): icon, app_icon and conversation_icon get a circle outline. App name and time are 12 sp regular. Title is 14 sp bold. Text and big_text are 14 sp regular. The font is the Samsung sec family.
- sweep is called from the panel pre-draw, throttled to 250 ms. The first pass dumps the view tree once to the log to help debugging.
- styleHeader runs from the wrapper hooks and calls size on app_name_text, time, title, text and big_text. size looks up the ids in com.android.systemui (fixed in v4.5.5, section 15, item 2).

## 12. Volume panel

The volume panel colors and dimensions come from the resource layer (Replacements). BlurBridge.installVolumeMotion also adds a short settle animation when VolumePanelView attaches. It scales the first child from 0.92 to 1 over 420 ms with the ONE_UI curve.

## 13. Companion app and update check

MainActivity (launcher) contains the following, top to bottom. A credit line (Made by @fijlowwwreal on tt & Claude). The title QSPort6 and a subtitle. An update card. A module status card that shows Active or Waiting, the tile count and the time since the last publish. A device card with the version name and status message from OneUICompatibility. An explanation card for the tile editor. The Use Android blur switch, which writes androidBlur into the config and notifies GridConfig.URI. The Long press menu when collapsed switch (default off), which writes quickLongPressMenu the same way. Getting started steps. A What you get list. A support notice (One UI 9 primary, 7 and 8 experimental, 6 and older and non-One UI devices unsupported). A version footer. All of these strings are hard-coded in Java. Only app_name is in strings.xml.

Update flow: on resume, if no tag is known, UpdateChecker.check sends a HEAD request to https://github.com/ysyhass/QsPort6/releases/latest with redirects off, and reads the Location header to get the tag. isNewer compares the first three numeric parts. When a newer tag exists it posts one notification per tag (channel updates; on Android 13 and later it asks for POST_NOTIFICATIONS first, and the last announced tag is kept in the updates prefs). UpdateChecker.changelog then fetches CHANGELOG.md at that tag from raw.githubusercontent.com. The card shows the new notes, or the installed notes from the bundled asset. The button opens the release page in a browser. There is no GitHub token and no API call.

OneUICompatibility reads ro.build.version.oneui through reflective SystemProperties.get. A numeric value of 10000 or more is divided by 10000, otherwise the major part is used. getStatus returns SUPPORTED for 9, EXPERIMENTAL for 7 and 8, and UNSUPPORTED for anything else. The hook gate in MainHook is OneUICompatibility.isSupported(), which is 7 to 9 (section 4).

Ui holds the palette (BG 10, 14, 25; CARD 22, 29, 45; ACCENT 104, 126, 255; GREEN, AMBER and RED; WHITE and MUTED text) and helpers for dp, shapes, ripple, cards, buttons and text. Motion holds ONE_UI, a PathInterpolator with control points 0.22, 0.25, 0, 1, and popIn, which animates scale and alpha over 420 ms.

## 14. Release process

PrepTalk.md (owner notes): run a test build first with ./gradlew assembleDebug and report it to the owner. Make the release only after the owner says the build is ready. Release sequence: git add, git commit, git push, git tag v followed by the version, git push origin with that tag. The tag triggers the workflow. Also update CHANGELOG.md with a new section and README.md with the changes. The example commit adds CHANGELOG.md, OldChangelog.md, README.md, app/build.gradle and app/src.

release.yml runs on tags starting with v, or on manual dispatch. Steps: checkout, JDK 17 (temurin), Gradle setup, Android SDK platform-tools, build-tools 36.0.0 added to the path, decode the KEYSTORE_BASE64 secret into the runner temp folder and check it with keytool (KEYSTORE_PASSWORD, KEY_ALIAS), run ./gradlew assembleRelease with signing properties injected from KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD, run apksigner verify on every release APK under build/outputs/apk/release, publish a GitHub release whose body is CHANGELOG.md and whose files are the release APKs, then delete the temporary keystore.

Version bump: change versionName and versionCode in app/build.gradle. The versionCode is date-like (2026121409) and must keep increasing.

## 15. Known issues and dead code (found by reading source, not by running)

Status at v4.5.7 (see section 18 for open problems): items 1, 2, 3, 4, 6, 8, 10 and 17 are fixed. Items 5, 7, 9 and 14 are partly fixed or mitigated. Items 11, 12 and 13 are still open. Item 15 is owner-only. Items 18 and 19 are open notes.


Ordered by importance.
1. Fixed in the follow-up pass: .gitignore has real newlines and ignores *.jks, *.keystore and keystore.base64 (checked with git check-ignore). qsport-release.jks, test-release.jks and keystore.base64 are untracked and not in the working tree. They remain in git history, so rotate the release key if the repository was ever public.
2. Fixed in v4.5.5: NotificationPort.size looks up the ids in com.android.systemui, so the card header font sizes apply.
3. Fixed since v4.5.3: installAreas, updateAreas and removeAreas are removed. Swipe up works through SwipeCol, as before.
4. Fixed since v4.5.3: the editing flag and its branch are removed, so Edit goes straight to TileEditorActivity.
5. Partly fixed: QsPanelHook.attachCompose and OneUICompatibility.isPrimaryTarget are removed. Still present: the unused wide parameter of LegacyPanel.wideRow (its calls pass true), and the TileEditorActivity.ripple copy of Ui.ripple.
6. Fixed: the unused Config constants (COLUMNS, ROWS_PER_PAGE, A_TILE_HEIGHT_DP, A_SIDE_PADDING_RATIO, A_PAGED_LAYOUT_HEIGHT_DP, A_PAGED_TOP_PADDING_DP, CLOCK_TO_DATE_SCALE, A_BRIGHTNESS_SIDE_RATIO, A_BRIGHTNESS_TOP_DP, A_BRIGHTNESS_BOTTOM_DP) are removed from Config.java.
7. Partly fixed: gradle/libs.versions.toml is removed, so the JDK 21 and unused-dependency mismatches are gone. Still open: the wrapper is Gradle 9.8.0 with AGP 8.5.2, and CI installs build-tools 36.0.0 while compileSdk is 34.
8. Fixed: MainHook gates on OneUICompatibility.isSupported(), so only One UI 7, 8 and 9 are hooked. The BLOCKED log text and the unsupported-device message now name the supported versions and the detected one.
9. Partly fixed: the tint colour is cached per resource id (IconPack.cachedColor). The tinted copy is still rebuilt on each load.
10. Fixed: LegacyPanel.publishTiles now runs the whole publish, including icon PNG conversion, on a background thread.
11. Brittle reflection. Names such as slide$1, _expansionFraction, mIconFrame, mBarRootView, mTileLayout, mSecBrightnessSliderController and the SecQSPanelCompose class, and the Samsung SemBlurInfo API, are tied to this exact One UI 9 build. Each System UI update may break one of them. Most places log and fall back.
12. addMissingTiles changes the real System UI tile list through changeTilesByUser. That is intended, but it persists.
13. Static state survives panel rebuilds: lastCfg, extraTiles, addedSpecs and extrasCollected. Because addedSpecs is kept, a custom or stock tile the user removed and then re-added in the same process is not re-added. Low impact.
14. Mitigated: ConfigProvider.call() rejects every caller except this app and System UI. The provider is still exported with no permission, so a signature permission would still be stronger.
15. Telegram.md and PrepTalk.md contain owner-only text. Do not change or push them.
16. The README counts and the config list were out of date. They were corrected in the README update made with this file.
17. Fixed in the follow-up pass: xposed-api/build/ is removed from the index with git rm --cached (staged deletion; the files stay on disk). The existing build/ rule in .gitignore covers it, so no new rule was needed.
18. PowerMenuPort depends on System UI resource names (sec_global_actions_icon, sec_global_actions_icon_label_view, sec_global_actions_label, sec_global_actions_key_settings) and on the module drawable oneui6_squircle. Its glyph extraction assumes white icons on a coloured circle. A System UI update may break it.
19. The power menu restyle is not in the What you get list on MainActivity. Adding it is an app text change, so it was not made in this documentation pass.

## 16. Editing rules for agents

- Do not hand-edit Replacements.java. It is generated, so regenerate it from the two APKs.
- Config.java switches and layout constants need a rebuild. The README documents the ones that matter.
- Changes users will see need a CHANGELOG.md section and a README.md update. Bump versionName and versionCode only when releasing.
- Do not run a release or push a tag until the owner says the test build is ready (PrepTalk rule).
- Do not modify PrepTalk.md or Telegram.md.
- Hooks must never throw into System UI. Wrap new hook code in try and log with the [QsPort] prefix (Config.TAG), as the existing code does.
- Do not call a tile click or longClick method directly from a listener. Long-click the stock tile view instead (nativeView, or the grid view own listener). Direct calls disconnect Wi-Fi (section 18).
- Panel and editor colors come from the System UI night resources. The app palette lives in Ui.java.
- Do not assume a library is available. The only build dependency is the compile-only Xposed stub.
- Test on One UI 9 first. One UI 7 and 8 are experimental.
- For device debugging, use the log lines listed in the README troubleshooting section.

## 17. Verification status

Verification at v4.5.7: the long-press code in LegacyPanel (PillTile listener, offIcon, nativeLongPress, the grid gate), GridConfig, the MainActivity switch card and the release workflow were read in this session. ./gradlew assembleDebug --offline succeeded after each code change. The release build runs in GitHub Actions on tag v4.5.7, and its result was not checked from this session. The rest of the verification from commit 2536cb7 still applies, except that section 6 steps 10 and 13 and section 9 are now updated.

## 18. Open problems at v4.5.7 (not yet fixed)

Problem A: the Wi-Fi wide tile does not open its menu on long press in expanded quick settings.
Tried 1: offIcon routed an off-icon long press to the tile longClick method, because opensMenu needs hasMenu and it stayed false for Wi-Fi. Result: the press reached the tile (log: pill long exp=1.0 sw=true hasMenu=true wide=true, then long press pill offIcon=true), and WifiTile.handleLongClick logged getLongClickIntent is null. Wi-Fi then disconnected and started a scan. Calling longClick directly is the wrong call for Wi-Fi.
Tried 2 (v4.5.7 build): nativeLongPress long-clicks the stock tile view, so its own listener runs. Stock long presses in the logs run GestureDetector LONG_PRESS and then SecQSDetailInteractor.showTileDetail with PopupDetailRequest. Not tested on the device yet. Test: long-press the Wi-Fi label in expanded quick settings, and check that Wi-Fi stays connected.

Problem B: the switch Long press menu when collapsed has no effect. With the switch off, the notification-panel tiles still open the Wi-Fi menu.
Tried 1 (v4.5.7 build): the PillTile listener returns early when expansion is below 0.5 and the switch is off. Result: the menu still opened from the notification-panel tiles. The logs show the gate has data: expansion goes 0.0 to 1.0 from _expansionFraction, and sw=true reaches LegacyPanel. So the gate is not blind.
Hypothesis (not confirmed): the six notification-panel tiles that still open the menu are stock Samsung header tiles. Their specs come first in the tile list (Wifi, Bluetooth, SoundMode, RotationLock, AirplaneMode, Flashlight), and LegacyPanel does not draw them, so no QsPort code sees their press.
Tried 2 (v4.5.7 build): grid tiles get setLongClickable from the pre-draw hook. Not tested on the device.
Next: confirm which views the header tiles are (log their view class and parent when the notification panel is built), or hook the stock header tile long click. Only then can the switch cover them.

Problem C: a grid Wi-Fi tile disconnected on long press in a test build. Cause: the grid listener had been replaced with a direct tile longClick call, the same mistake as Problem A. Fixed by removing that override, so the stock listener runs again. Not tested on the device.

Diagnostics in v4.5.7 (remove once A and B are fixed): LegacyPanel logs pill long with exp, sw, hasMenu, wide and mLong, and long press pill offIcon. Search the LSPosed logs for long press and pill long.

Another module runs in the same System UI process: dev.denver.dressroomadvanced. Its logs show media artwork and accessibility shortcut errors, not tiles. Disable it when testing, to rule it out.

Also in this build: the PillTile click listener opens a wide tile menu only when expansion is at least 0.5 or the switch is on, and it logs pill click. This came from the earlier diagnostic work and has not been tested on the device. Check it with Problem B.
Test checklist for the next session: reconnect Wi-Fi after each long press test. Expanded quick settings: a Wi-Fi wide label long press opens the detail and Wi-Fi stays connected. Switch off, collapsed: a long press on the notification-panel tiles does nothing. Switch on: the old behaviour returns.
