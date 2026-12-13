package com.qsport;

/** Compile-time switches. Rebuild after changing. */
final class Config {
    private Config() {}

    static final String TARGET = "com.android.systemui";

    /** Corner radii, text sizes, icon sizes, paddings, heights taken from system A. */
    static final boolean APPLY_DIMENS = true;
    /** Light/dark colors that differ between A and B (tile on/off, media strokes, ...). */
    static final boolean APPLY_COLORS = true;
    /** Tile icons, brightness slider, notification/QS buttons and backgrounds taken from A. */
    static final boolean APPLY_DRAWABLES = true;

    /** EXPERIMENTAL: replace B's Compose QS panel with a View-based, A-style panel (paged tile grid). */
    static final boolean USE_LEGACY_PANEL = true;
    /** Space above the panel for the header (clock/date/status icons), in dp. Tune to your device. */
    /** Used only if the header view cannot be found; normally the panel starts below the date/buttons row. */
    static final int PANEL_TOP_PADDING_DP = 112;
    static final int COLUMNS = 4;
    static final int ROWS_PER_PAGE = 3;
    // ---- One UI 6 (system A) metrics, taken from its SystemUI ----
    static final int A_TILE_WIDTH_DP = 70;            // tile_expanded_width
    static final int A_TILE_HEIGHT_DP = 88;           // tile_expanded_height
    static final float A_SIDE_PADDING_RATIO = 0.0192f; // TileLayout side margin = panel width * ratio
    static final int A_PAGED_LAYOUT_HEIGHT_DP = 320;  // paged_tile_layout_height
    static final int A_PAGED_TOP_PADDING_DP = 18;     // paged_tile_bar_top_padding
    static final int A_PAGE_INDICATOR_HEIGHT_DP = 17; // sec_qs_panel_page_indicator_container_height
    static final int BRIGHTNESS_TRACK_DP = 26;        // used if the notification slider's thickness can't be read
    static final int BRIGHTNESS_TRACK_EXTRA_DP = 3;   // added on top, raise for a fatter slider
    static final int LAND_COLUMNS = 7;                // landscape: one row of tiles, like One UI 6
    static final float LAND_SIDE_FRACTION = 0.05f;    // landscape side margin, share of screen width
    static final float CLOCK_TO_DATE_SCALE = 1.1f;    // notification panel time, relative to the date
    static final int ICON_GLYPH_INSET_DP = 2;         // empty space inside the header icons
    static final int A_BRIGHTNESS_HEIGHT_DP = 34;     // brightness_slider_height
    static final float A_BRIGHTNESS_SIDE_RATIO = 0.0555f; // qs_brightness_bar_side_padding_ratio
    static final int A_BRIGHTNESS_TOP_DP = 8;         // qs_brightness_margin_top
    static final int A_BRIGHTNESS_BOTTOM_DP = 16;     // qs_brightness_margin_bottom
    static final int A_BRIGHTNESS_ICON_DP = 24;       // brightness_slider_icon_size
    static final int A_BRIGHTNESS_ICON_START_DP = 12;
    // ---- One UI 6 separate-mode QS panel layout (from reference + A resources) ----
    static final int SIDE_MARGIN_DP = 20;        // distance of cards / wide tiles from the screen edge
    static final int WIDE_TILE_HEIGHT_DP = 70;   // large_tile_temp_height
    static final int WIDE_TILE_GAP_DP = 12;      // large_tile_temp_between_margin
    static final int CARD_RADIUS_DP = 28;
    static final int WIDE_TILE_RADIUS_DP = 26;
    static final int CARD_GAP_DP = 16;
    static final int GRID_CELL_MIN_DP = 72;            // smallest tile cell when portrait has to fit more rows
    static final int GRID_CELL_HEIGHT_DP = 86;
    static final int GRID_ROW_MARGIN_DP = 10;
    static final int BOTTOM_PADDING_DP = 48;
    /**
     * Which tiles go where, matched against QSTile.getTileSpec() (lower-case, "contains"). One array per slot.
     * Anything not matched ends up in the paged grid. All specs are printed in the log as "[QsPort] tile specs: ...".
     */
    static final String[][] TOP_SPECS = {{"wifi"}, {"bt", "bluetooth"}};
    static final String[][] MINI_SPECS = {{"eyecomfort", "eye_comfort", "eyecare", "reducebright", "eye comfort"}, {"dark", "night", "uimode"}};
    static final String[][] BOTTOM_SPECS = {{"smartview", "smart_view", "smart view", "mirror", "cast"}, {"devicecontrol", "device_control", "device control", "controls"}};
    static final String TAG = "[QsPort]";
}
