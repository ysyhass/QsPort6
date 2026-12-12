# QSPort6 (OneUI 6)

**README.md is outdated, don't listen to it. Just install the app and read there.**
Expect a lot of bugs and crashes, I suggest using LSPosed instead of Vector as LSPosed has auto safe mode after something breaks.

Gives One UI 9.0 (system B) the quick settings and notification panel style of One UI 6.x (system A).
Scope: `com.android.systemui`. Same replacement is used for separate and together panel modes.

Install: build `app` (`./gradlew assembleRelease`), install, enable in LSPosed/Vector, scope System UI, restart System UI.
Switches for dimens/colors/drawables: `app/src/main/java/com/qsport/Config.java`.

## How it works
`Replacements.java` and `app/src/main/res` are generated from the two SystemUI APKs: every resource that exists
in both, belongs to the QS/notification families, and differs, is served from A at runtime
(`XResources.setReplacement`). Day/night follows the system theme.

## Covered
- 47 dimens: notification_corner_radius 36->22, panel_bar_corner_radius 34->22, brightness slider radius/height,
  tile icon size, tile/label text sizes, QS edit radii, detail text sizes, media seek bar, etc.
- 36 colors with day/night variants (tile on/off/dim, media strokes, edit/flashlight/seekbar colors, ...).
- 186 drawables (incl. inline vector parts they depend on): QS tile icons on/off, quick_panel_icon_*, brightness slider,
  footer/edit/detail/media buttons, notification shelf/guts/icon backgrounds.

## Not covered (needs layout/code changes, not resources)
- Layout structure (B's `qs_panel`, `status_bar_expanded`, Compose-based `SecQSPanelComposeRoot`).
- Drawables using SeslRecoil / private attrs / custom classes: notification_material_bg (row background),
  notification_guts_bg, qs_media_background, qs_media_*_button, qs_footer_actions_background.
- Resources with orientation/size/language variants (tablet, fold, landscape) are left as B.

## Experimental legacy QS panel (Config.USE_LEGACY_PANEL)
Hooks `SecQSPanelCompose.attachComposeView` and puts a View-based panel in the Compose root: A-style brightness
slider + paged 4x3 grid of B's own `SecQSTileView` tiles, fed from `QSHostAdapter.getTiles()`. On any error the
Compose panel is kept. Tune `PANEL_TOP_PADDING_DP`, `COLUMNS`, `ROWS_PER_PAGE` in `Config.java`.
Log tag: `[QsPort]` (LSPosed log). Missing vs A: edit button/footer, media player, detail panels, smart brightness.
