package com.qsport;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Locale;

import de.robv.android.xposed.XposedBridge;

/**
 * View-based One UI 6 style (separate mode) quick settings panel:
 * icon row, two wide tiles, a card with the paged labelled tile grid, a card with the brightness bar
 * and two mini tiles, and two wide tiles at the bottom. Tiles come from SystemUI's own tile host,
 * everything is reached by reflection.
 */
final class LegacyPanel {

    private static final String PKG = "com.android.systemui";

    private final ClassLoader cl;
    private final Object host;
    private final Object adapter;
    private final FrameLayout root;
    private final Context ctx;
    private final List<Record> records = new ArrayList<>();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private View panelView;
    private LinearLayout iconRow;
    private Pager pager;
    private LinearLayout dots;
    private SeekBar brightness;
    private ContentObserver brightnessObserver;
    private Object flow;
    private Method flowGet;
    private ViewTreeObserver.OnPreDrawListener preDraw;
    private float lastLogged = -2f;
    private Map<Object, Object> aCollapsible, aNonCollapsible, aSlidable;
    private java.lang.reflect.Constructor<?> rectCtor;
    private ViewTreeObserver.OnPreDrawListener areaListener;
    private String areaSig = "";
    private View brightnessWrap;
    private Object controller;
    private Object brightnessBar;
    private int nativeBarHeight;
    private ContentObserver cfgObserver;
    private static volatile GridConfig lastCfg = new GridConfig();
    private final Runnable rebuildNow = new Runnable() { @Override public void run() {
        if (!alive || editing || panelView == null) return;
        detachViews();
        try { attach(); lastCount = tileCount(); } catch (Throwable t) { log("rebuild failed: " + t); }
    }};
    private boolean editing;
    private int cellShrink, builtRows;
    private boolean portraitOverflow, iconsHidden;
    private View fitBody;
    private String capKey;
    private LinearLayout floatIcons;
    private boolean shifted;
    private int builtOrientation;

    void setController(Object c) { controller = c; }
    private boolean alive;
    private int retries;
    private int lastCount = -1;

    // reflection handles (resolved once per attach)
    private Method mClick, mLongClick, mLabel;

    private interface Updater { void apply(Object state); }

    private static final class Record {
        Object tile; View view; Object callback; Updater updater;
    }

    LegacyPanel(ClassLoader cl, Object host, Object adapter, FrameLayout root) {
        this.cl = cl; this.host = host; this.adapter = adapter; this.root = root; this.ctx = root.getContext();
    }

    // ---------------- lifecycle ----------------

    private int tileCount() {
        try {
            Collection<?> c = (Collection<?>) host.getClass().getMethod("getTiles").invoke(host);
            return c == null ? 0 : c.size();
        } catch (Throwable t) { return 0; }
    }

    /** Builds the panel as soon as SystemUI's tiles are loaded, rebuilds when their count changes. */
    void start(final Runnable giveUp) {
        alive = true;
        if (clockSizer == null) {
            clockSizer = new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() { matchClockToDate(); NotificationPort.sweep(root.getRootView()); landscapeHeader(); fitPortrait(); fadeIcons(); return true; }
            };
            root.getViewTreeObserver().addOnPreDrawListener(clockSizer);
        }
        uiHandler.post(new Runnable() {
            @Override public void run() {
                if (!alive) return;
                long delay = 500;
                try {
                    if (panelView == null) {
                        attach();
                        lastCount = tileCount();
                        delay = 2000;
                    } else if (tileCount() != lastCount) {
                        detachViews();
                        attach();
                        lastCount = tileCount();
                        delay = 2000;
                    } else {
                        delay = 2000;
                    }
                } catch (IllegalStateException notReady) {
                    if (++retries > 60 && panelView == null) { alive = false; log("tiles never loaded, giving up"); giveUp.run(); return; }
                } catch (Throwable t) {
                    log("panel build failed: " + t);
                    if (panelView == null) { alive = false; giveUp.run(); return; }
                }
                uiHandler.postDelayed(this, delay);
            }
        });
    }

    void stop() {
        alive = false;
        if (clockSizer != null) { try { root.getViewTreeObserver().removeOnPreDrawListener(clockSizer); } catch (Throwable ignored) { } clockSizer = null; }
        detachViews();
        shiftHeader("carrier_group", 0);
        shiftHeader("shade_header_system_icons", 0);
    }

    /** Portrait: makes the chosen number of rows fit by trimming the bottom gap first, then the tile cells. */
    private void fitPortrait() {
        try {
            if (ctx.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) return;
            if (builtRows >= 4 || fitBody == null || fitBody.getHeight() == 0 || fitBody.isLayoutRequested() || !panelOnScreen()) return;
            android.util.DisplayMetrics real = new android.util.DisplayMetrics();
            ((android.view.WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(real);
            android.view.WindowInsets in = root.getRootWindowInsets();
            int nav = in == null ? 0 : in.getStableInsetBottom();
            int header = iconRow == null || iconRow.getVisibility() == View.GONE ? 0 : iconRow.getHeight();
            int over = fitBody.getHeight() - (real.heightPixels - nav - panelView.getPaddingTop() - header);
            if (over <= 0) return;
            if (fitBody.getPaddingBottom() > dp(12)) {
                fitBody.setPadding(0, 0, 0, Math.max(dp(12), fitBody.getPaddingBottom() - over));
                return;
            }
            int next = Math.min(dp(Config.GRID_CELL_HEIGHT_DP - Config.GRID_CELL_MIN_DP), cellShrink + (over + builtRows - 1) / builtRows);
            if (next > cellShrink) {
                cellShrink = next;
                log("shrinking tile rows by " + next + "px to fit " + builtRows + " rows");
                uiHandler.removeCallbacks(rebuildNow);
                uiHandler.post(rebuildNow);
            } else {
                portraitOverflow = true; // cannot shrink further: scrolling beats cards that cannot be reached
            }
        } catch (Throwable t) { log("fit " + t); }
    }

    /** Fades the three header buttons out while scrolled cards reach them, and back in once they are clear. */
    private void fadeIcons() {
        try {
            LinearLayout row = floatIcons != null ? floatIcons : iconRow;
            if (row == null || fitBody == null || row.getChildCount() == 0 || !(fitBody.getParent() instanceof View)) return;
            View button = row.getChildAt(0);
            int[] at = new int[2];
            button.getLocationOnScreen(at);
            int bottom = at[1] + button.getHeight();
            fitBody.getLocationOnScreen(at);
            boolean hide = ((View) fitBody.getParent()).getScrollY() > 0 && at[1] < bottom;
            if (hide == iconsHidden) return;
            iconsHidden = hide;
            for (int i = 0; i < row.getChildCount(); i++) {
                View v = row.getChildAt(i);
                v.setEnabled(!hide);
                v.setClickable(!hide);
                v.animate().alpha(hide ? 0f : 1f).setDuration(150).start();
            }
        } catch (Throwable ignored) { }
    }

    private View windowView(String id) {
        return root.getRootView().findViewById(ctx.getResources().getIdentifier(id, "id", PKG));
    }

    private void shiftHeader(String id, float x) {
        View v = windowView(id);
        if (v != null && v.getTranslationX() != x) v.setTranslationX(x);
    }

    private boolean panelOnScreen() {
        if (panelView == null || !panelView.isShown()) return false;
        float alpha = 1f;
        for (Object p = panelView; p instanceof View; p = ((View) p).getParent()) alpha *= ((View) p).getAlpha();
        android.graphics.Rect seen = new android.graphics.Rect();
        return alpha > 0.5f && panelView.getGlobalVisibleRect(seen) && seen.width() > panelView.getWidth() / 2;
    }

    /** Landscape: keeps carrier and battery inside the side margins and puts the three buttons right of the battery. */
    private void landscapeHeader() {
        try {
            Resources r = ctx.getResources();
            boolean land = r.getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
            View carrier = windowView("carrier_group"), sys = windowView("shade_header_system_icons");
            if (!land) {
                if (shifted) { shiftHeader("carrier_group", 0); shiftHeader("shade_header_system_icons", 0); shifted = false; }
                if (floatIcons != null) floatIcons.setVisibility(View.GONE);
                return;
            }
            int screen = r.getDisplayMetrics().widthPixels;
            int side = Math.round(screen * Config.LAND_SIDE_FRACTION);
            boolean buttons = floatIcons != null && sys != null && panelOnScreen();
            int[] at = new int[2];
            if (carrier != null) {
                carrier.getLocationOnScreen(at);
                shiftHeader("carrier_group", Math.max(0, side - (at[0] - carrier.getTranslationX())));
                shifted = true;
            }
            if (sys != null) {
                sys.getLocationOnScreen(at);
                float right = at[0] - sys.getTranslationX() + sys.getWidth();
                int reserve = buttons ? floatIcons.getWidth() + dp(12) : 0;
                shiftHeader("shade_header_system_icons", -Math.max(0, right - (screen - side)) - reserve);
                shifted = true;
            }
            if (floatIcons == null) return;
            floatIcons.setVisibility(buttons ? View.VISIBLE : View.INVISIBLE);
            if (!buttons) return;
            sys.getLocationOnScreen(at);
            int[] win = new int[2];
            root.getRootView().getLocationOnScreen(win);
            float x = screen - side - floatIcons.getWidth() - win[0];
            float y = at[1] + (sys.getHeight() - floatIcons.getHeight()) / 2f - win[1];
            if (floatIcons.getTranslationX() != x) floatIcons.setTranslationX(x);
            if (floatIcons.getTranslationY() != y) floatIcons.setTranslationY(y);
        } catch (Throwable ignored) { }
    }

    private ViewTreeObserver.OnPreDrawListener clockSizer;
    private boolean loggedWidth;

    private void styleHeaderText(TextView t) {
        float size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16, ctx.getResources().getDisplayMetrics());
        if (Math.abs(t.getTextSize() - size) > 0.5f) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        if (headerFace == null) {
            headerFace = android.graphics.Typeface.create(android.graphics.Typeface.create("sec", android.graphics.Typeface.NORMAL), 400, false);
        }
        if (t.getTypeface() != headerFace) t.setTypeface(headerFace);
        if (t.getCurrentTextColor() != 0xFFFAFAFA) t.setTextColor(0xFFFAFAFA);
    }

    private android.graphics.Typeface headerFace;

    /** One UI 6 header: the time is the same size as the date. */
    private void matchClockToDate() {
        try {
            Resources r = ctx.getResources();
            View header = root.getRootView().findViewById(r.getIdentifier("quick_qs_date_buttons", "id", PKG));
            if (header == null) return;
            if (!loggedWidth && root.getWidth() > 0) {
                loggedWidth = true;
                log("panel width=" + root.getWidth() + " screen=" + r.getDisplayMetrics().widthPixels);
            }
            View clock = header.findViewById(r.getIdentifier("header_clock", "id", PKG));
            View date = header.findViewById(r.getIdentifier("header_date", "id", PKG));
            if (!(clock instanceof TextView) || !(date instanceof TextView)) return;
            // One UI 6: time and date share one style, 16sp regular Samsung font
            styleHeaderText((TextView) clock);
            styleHeaderText((TextView) date);
        } catch (Throwable ignored) { }
    }

    // ---------------- build ----------------

    void attach() throws Exception {
        Class<?> qsTile = cl.loadClass("com.android.systemui.plugins.qs.QSTile");
        Class<?> tileViewBase = cl.loadClass("com.android.systemui.plugins.qs.QSTileView");
        Class<?> tileView = cl.loadClass("com.android.systemui.qs.tileimpl.SecQSTileView");
        Class<?> callbackCls = cl.loadClass("com.android.systemui.plugins.qs.QSTile$Callback");
        Class<?> stateCls = cl.loadClass("com.android.systemui.plugins.qs.QSTile$State");

        Collection<?> all = (Collection<?>) host.getClass().getMethod("getTiles").invoke(host);
        if (all == null || all.isEmpty()) throw new IllegalStateException("no tiles yet");

        final Method isAvailable = qsTile.getMethod("isAvailable");
        final Method getSpec = qsTile.getMethod("getTileSpec");
        try { mLabel = qsTile.getMethod("getTileLabel"); } catch (Throwable t) { mLabel = null; }
        final Method addCallback = qsTile.getMethod("addCallback", callbackCls);
        final Method setListening = qsTile.getMethod("setListening", Object.class, boolean.class);
        final Method refresh = qsTile.getMethod("refreshState");
        final Method getState = qsTile.getMethod("getState");
        mClick = findOneArg(qsTile, "click");
        mLongClick = findOneArg(qsTile, "longClick");
        final Method viewInit = tileViewBase.getMethod("init", qsTile);
        final Method viewState = tileViewBase.getMethod("onStateChanged", stateCls);

        // ---- sort tiles into slots ----
        List<Object> pool = new ArrayList<>();
        StringBuilder specs = new StringBuilder();
        for (Object t : all) {
            try {
                if (!(Boolean) isAvailable.invoke(t)) continue;
                pool.add(t);
                specs.append(getSpec.invoke(t)).append(' ');
            } catch (Throwable ignored) { }
        }
        if (pool.isEmpty()) throw new IllegalStateException("no usable tiles");
        log("tile specs: " + specs);
        Object[] top = take(pool, getSpec, mLabel, Config.TOP_SPECS);
        Object[] mini = take(pool, getSpec, mLabel, Config.MINI_SPECS);
        Object[] bottom = take(pool, getSpec, mLabel, Config.BOTTOM_SPECS);
        if (top[0] == null && top[1] == null) { // nothing matched: use the first two as the wide tiles
            top[0] = pool.size() > 0 ? pool.remove(0) : null;
            top[1] = pool.size() > 0 ? pool.remove(0) : null;
        }

        // ---- user configuration of the tiles card (set in the QSPort6 app) ----
        final GridConfig cfg = loadConfig();
        addMissingTiles(cfg);
        schedulePublish(new ArrayList<>(pool), getSpec, getState);
        pool = cfg.arrange(pool, new GridConfig.Key<Object>() {
            @Override public String spec(Object t) { try { return String.valueOf(getSpec.invoke(t)); } catch (Throwable e) { return ""; } }
        }, true);
        final boolean land = ctx.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        builtOrientation = ctx.getResources().getConfiguration().orientation;
        final String key = cfg.rows + "/" + ctx.getResources().getDisplayMetrics().heightPixels;
        if (!key.equals(capKey)) { capKey = key; cellShrink = 0; portraitOverflow = false; }
        final int cols = land ? Config.LAND_COLUMNS : cfg.cols, rows = land ? 1 : cfg.rows;
        builtRows = rows;
        iconsHidden = false;

        // ---- layout ----
        final int side = land ? Math.round(ctx.getResources().getDisplayMetrics().widthPixels * Config.LAND_SIDE_FRACTION)
                : dp(Config.SIDE_MARGIN_DP);
        LinearLayout col = new SwipeCol(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setPadding(0, dp(Config.PANEL_TOP_PADDING_DP), 0, 0);

        iconRow = buildIconRow(side);
        col.addView(iconRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));

        // everything below the header row scrolls
        final LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setClipChildren(false);
        body.setPadding(0, 0, 0, dp(land ? 12 : Config.BOTTOM_PADDING_DP));
        fitBody = body;
        PanelScroll scroll = new PanelScroll(ctx, col);
        scroll.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((SwipeCol) col).scroll = scroll;
        if (land) { // One UI 6 landscape: all four wide tiles in one row at the top
            top = new Object[]{top[0], top[1], bottom[0], bottom[1]};
            bottom = new Object[bottom.length];
        }

        // wide tiles (top)
        LinearLayout topRow = wideRow(top, true, addCallback, setListening, getState, refresh);
        if (topRow != null) body.addView(topRow, lp(side, 6, side, 0));

        // card 1: paged grid
        LinearLayout card1 = card();
        pager = new Pager(ctx);
        LinearLayout pages = new LinearLayout(ctx);
        pages.setOrientation(LinearLayout.HORIZONTAL);
        final int gridH = dp(Config.GRID_CELL_HEIGHT_DP * rows + Config.GRID_ROW_MARGIN_DP * (rows + 1)) - cellShrink * rows;
        pager.addView(pages, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, gridH));
        card1.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, gridH));
        dots = new LinearLayout(ctx);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        card1.addView(dots, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(Config.A_PAGE_INDICATOR_HEIGHT_DP)));

        final int perPage = cols * rows;
        int n = 0;
        TileGrid grid = null;
        for (Object tile : pool) {
            try {
                if (n % perPage == 0) {
                    grid = new TileGrid(ctx, cols, rows, gridH);
                    pages.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, gridH));
                }
                final View v = makeGridTile(tileView);
                viewInit.invoke(v, tile);
                try { tileViewBase.getMethod("setShowLabels", boolean.class).invoke(v, true); } catch (Throwable ignored) {
                    try { v.getClass().getMethod("setShowLabels", boolean.class).invoke(v, true); } catch (Throwable ignored2) { }
                }
                Updater up = new Updater() { @Override public void apply(Object s) {
                    try { viewState.invoke(v, s); } catch (Throwable t) { log("state " + t); }
                }};
                register(tile, v, up, callbackCls, addCallback);
                grid.addView(v);
                n++;
            } catch (Throwable t) { log("grid tile skipped: " + t); }
        }
        int pageCount = Math.max(1, (n + perPage - 1) / perPage);
        for (int i = 0; i < pageCount; i++) {
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(5), dp(5));
            dlp.leftMargin = dp(3); dlp.rightMargin = dp(3);
            dots.addView(dot(i == 0), dlp);
        }
        dots.setVisibility(pageCount > 1 ? View.VISIBLE : View.INVISIBLE);
        pager.setPages(pageCount, dots);
        LinearLayout.LayoutParams c1 = lp(side, Config.CARD_GAP_DP, side, 0);
        body.addView(card1, c1);

        // card 2: brightness + mini tiles
        LinearLayout card2 = card();
        card2.setPadding(0, dp(12), 0, dp(12));
        if (land) { card2.setOrientation(LinearLayout.HORIZONTAL); card2.setGravity(Gravity.CENTER_VERTICAL); }
        View bright;
        boolean nativeBar = true;
        try {
            bright = nativeBrightness();
        } catch (Throwable t) {
            log("native brightness bar unavailable, using fallback slider: " + t);
            nativeBar = false;
            bright = buildBrightness();
        }
        brightnessWrap = bright;
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(land ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
                nativeBar ? nativeBarHeight : dp(Config.A_BRIGHTNESS_HEIGHT_DP));
        // the stock bar resets its own side padding to 0, so the margin comes from here (same 20dp as the mini tiles row)
        int sideMargin = dp(nativeBar ? 20 : 16);
        blp.leftMargin = sideMargin; blp.rightMargin = sideMargin;
        if (land) { blp.weight = 1f; blp.rightMargin = dp(8); }
        card2.addView(bright, blp);
        LinearLayout miniRow = new LinearLayout(ctx);
        miniRow.setOrientation(LinearLayout.HORIZONTAL);
        boolean anyMini = false;
        for (Object t : mini) {
            if (t == null) continue;
            anyMini = true;
            PillTile p = new PillTile(ctx, false);
            wirePill(p, t, callbackCls, addCallback);
            miniRow.addView(p, new LinearLayout.LayoutParams(0, dp(46), miniWeight(t)));
        }
        if (anyMini) {
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(land ? 0 : ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
            mlp.topMargin = land ? 0 : dp(10);
            mlp.leftMargin = land ? dp(8) : dp(20); mlp.rightMargin = dp(land ? 12 : 20);
            if (land) mlp.weight = 1.1f;
            card2.addView(miniRow, mlp);
        }
        body.addView(card2, lp(side, Config.CARD_GAP_DP, side, 0));

        // wide tiles (bottom)
        LinearLayout bottomRow = wideRow(bottom, true, addCallback, setListening, getState, refresh);
        if (bottomRow != null) body.addView(bottomRow, lp(side, Config.CARD_GAP_DP, side, 0));

        root.setVisibility(View.VISIBLE);
        View win = root.getRootView();
        if (land && win instanceof FrameLayout && windowView("shade_header_system_icons") != null) {
            floatIcons = buildIconRow(0);
            floatIcons.setPadding(0, 0, 0, 0);
            for (int i = 0; i < floatIcons.getChildCount(); i++) floatIcons.getChildAt(i).setTranslationY(0);
            floatIcons.setVisibility(View.INVISIBLE);
            ((FrameLayout) win).addView(floatIcons, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));
            iconRow.setVisibility(View.GONE);
        }
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panelView = col;
        trackHeader(col);
        installExpansion(col);

        // ---- go live ----
        for (Record r : records) {
            try {
                setListening.invoke(r.tile, this, true);
                refresh.invoke(r.tile);
                Object st = getState.invoke(r.tile);
                if (st != null) r.updater.apply(st);
            } catch (Throwable t) { log("listen " + t); }
        }
        cfgObserver = new ContentObserver(uiHandler) {
            @Override public void onChange(boolean selfChange) {
                uiHandler.removeCallbacks(rebuildNow);
                uiHandler.postDelayed(rebuildNow, 150);
            }
        };
        try { ctx.getContentResolver().registerContentObserver(GridConfig.URI, false, cfgObserver); } catch (Throwable t) { log("config observer " + t); }
        log("panel attached: wide=" + count(top) + " mini=" + count(mini) + " bottom=" + count(bottom) + " grid=" + n + " pages=" + pageCount);
    }

    private static int count(Object[] a) { int c = 0; for (Object o : a) if (o != null) c++; return c; }

    /** Share of the row a mini tile gets: proportional to what its label needs, so the row is filled and nothing is cut off. */
    private float miniWeight(Object tile) {
        try {
            CharSequence l = mLabel != null ? (CharSequence) mLabel.invoke(tile) : null;
            if (l == null) return 1f;
            Paint paint = new Paint();
            paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13, ctx.getResources().getDisplayMetrics()));
            paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            return paint.measureText(l.toString()) + dp(34 + 10 + 14);
        } catch (Throwable t) { return 1f; }
    }

    /** SystemUI's own notification-panel brightness bar (Samsung slider, icons and dots menu). */
    private View nativeBrightness() throws Exception {
        Object bar = QsPanelHook.newBrightnessBar();
        Class<?> c = bar.getClass();
        FrameLayout holder = new FrameLayout(ctx);
        c.getMethod("inflateViews", ViewGroup.class).invoke(bar, holder);
        View rootView = (View) findField(c, "mBarRootView").get(bar);
        if (rootView == null) throw new IllegalStateException("bar has no root view");
        try {
            View tiles = (View) findField(c, "mTileLayout").get(bar);
            if (tiles != null) tiles.setVisibility(View.GONE); // the bar's own tile row is not used here
        } catch (Throwable ignored) { }
        if (rootView.getParent() instanceof ViewGroup) ((ViewGroup) rootView.getParent()).removeView(rootView);
        try { c.getMethod("setExpanded", boolean.class).invoke(bar, true); } catch (Throwable ignored) { }
        try { c.getMethod("setListening", boolean.class).invoke(bar, true); } catch (Throwable t) { log("bar listening " + t); }
        brightnessBar = bar;
        matchSliderThickness(bar, rootView);
        nativeBarHeight = dimen("sec_brightness_height", 44);
        return rootView;
    }

    private static View sliderOf(Object bar) throws Exception {
        Object ctl = findField(bar.getClass(), "mSecBrightnessSliderController").get(bar);
        Object view = findField(ctl.getClass(), "view").get(ctl);
        Object sec = findField(view.getClass(), "mSecBrightnessSliderView").get(view);
        return (View) sec.getClass().getMethod("getSlider").invoke(sec);
    }

    /** Makes our copy's track as thin as the notification panel's. Re-applied because SystemUI can reset it. */
    private void matchSliderThickness(Object copy, View rootView) {
        try {
            final android.widget.ProgressBar slider = (android.widget.ProgressBar) sliderOf(copy);
            rootView.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                private boolean logged;
                @Override public boolean onPreDraw() {
                    if (slider.getHeight() == 0) return true;
                    int current = slider.getMaxHeight();
                    int stock = 0;
                    try {
                        Object bar = QsPanelHook.stockBrightnessBar();
                        if (bar != null) stock = ((android.widget.ProgressBar) sliderOf(bar)).getMaxHeight();
                    } catch (Throwable ignored) { }
                    int fallback = dp(Config.BRIGHTNESS_TRACK_DP);
                    boolean useStock = stock > 0 && stock < dp(Config.A_BRIGHTNESS_HEIGHT_DP);
                    int target = Math.min((useStock ? stock : fallback) + dp(Config.BRIGHTNESS_TRACK_EXTRA_DP),
                            dp(Config.A_BRIGHTNESS_HEIGHT_DP));
                    if (!logged) {
                        logged = true;
                        log("slider thickness px: ours=" + current + " stock=" + stock + " using=" + target);
                    }
                    if (current == target) return true;
                    slider.setMaxHeight(target);
                    // SeekBar only repositions its track on a size change, so force one
                    int l = slider.getLeft(), t = slider.getTop(), r = slider.getRight(), b = slider.getBottom();
                    slider.layout(l, t, r, b - 1);
                    slider.layout(l, t, r, b);
                    return false;
                }
            });
        } catch (Throwable t) { log("slider thickness: " + t); }
    }

    private LinearLayout wideRow(Object[] tiles, boolean wide, Method addCallback, Method setListening, Method getState, Method refresh) throws Exception {
        if (count(tiles) == 0) return null;
        Class<?> callbackCls = cl.loadClass("com.android.systemui.plugins.qs.QSTile$Callback");
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < tiles.length; i++) {
            if (tiles[i] == null) continue;
            PillTile p = new PillTile(ctx, true);
            wirePill(p, tiles[i], callbackCls, addCallback);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(Config.WIDE_TILE_HEIGHT_DP), 1f);
            if (i > 0 && count(new Object[]{tiles[0]}) > 0) l.leftMargin = dp(Config.WIDE_TILE_GAP_DP);
            row.addView(p, l);
        }
        return row;
    }

    private void wirePill(final PillTile p, final Object tile, Class<?> callbackCls, Method addCallback) throws Exception {
        // SystemUI's own tile view is a LaunchableView and wires click / long click exactly like the stock panel
        // (a plain view crashes tiles that launch activities, e.g. SmartThings). It sits invisible inside the pill.
        Class<?> tileView = cl.loadClass("com.android.systemui.qs.tileimpl.SecQSTileView");
        Class<?> tileViewBase = cl.loadClass("com.android.systemui.plugins.qs.QSTileView");
        Class<?> qsTile = cl.loadClass("com.android.systemui.plugins.qs.QSTile");
        Class<?> stateCls = cl.loadClass("com.android.systemui.plugins.qs.QSTile$State");
        final View nv = makeNativeTile(tileView);
        tileViewBase.getMethod("init", qsTile).invoke(nv, tile);
        final Method nvState = tileViewBase.getMethod("onStateChanged", stateCls);
        p.attachNative(nv);
        Updater up = new Updater() { @Override public void apply(Object s) {
            p.update(s);
            try { p.hasMenu = s.getClass().getField("handlesLongClick").getBoolean(s); } catch (Throwable ignored) { }
            try { nvState.invoke(nv, s); } catch (Throwable ignored) { }
        }};
        register(tile, p, up, callbackCls, addCallback);
        p.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            // wide tiles: the icon toggles, the rest of the pill opens the menu when the tile has one
            boolean menu = p.opensMenu();
            if (!p.nativeClick(menu)) invoke(menu ? mLongClick : mClick, tile, v);
        }});
        p.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View v) {
            if (!p.nativeClick(true)) invoke(mLongClick, tile, v);
            return true;
        }});
    }

    private void invoke(Method m, Object tile, View from) {
        if (m == null) return;
        try { m.invoke(tile, expandable(from)); } catch (Throwable t) { log("tile action " + t); }
    }

    /** Expandable.fromView(view), so tiles open their menus the same way as with SystemUI's own tile views. */
    private Object expandable(View v) {
        try {
            Class<?> e = cl.loadClass("com.android.systemui.animation.Expandable");
            Object comp = e.getField("Companion").get(null);
            return comp.getClass().getMethod("fromView", View.class).invoke(comp, v);
        } catch (Throwable t) { return null; }
    }

    private void register(Object tile, View view, final Updater up, Class<?> callbackCls, Method addCallback) throws Exception {
        final Handler main = new Handler(Looper.getMainLooper());
        Object cb = Proxy.newProxyInstance(cl, new Class<?>[]{callbackCls}, new InvocationHandler() {
            @Override public Object invoke(Object proxy, Method m, final Object[] a) {
                String name = m.getName();
                if (name.equals("onStateChanged")) {
                    final Object state = a[0];
                    main.post(new Runnable() { @Override public void run() { up.apply(state); } });
                    return null;
                }
                if (name.equals("hashCode")) return System.identityHashCode(proxy);
                if (name.equals("equals")) return proxy == a[0];
                if (name.equals("toString")) return "QsPortCallback";
                return null;
            }
        });
        addCallback.invoke(tile, cb);
        Record r = new Record(); r.tile = tile; r.view = view; r.callback = cb; r.updater = up;
        records.add(r);
    }

    private View makeNativeTile(Class<?> tileView) throws Exception {
        try {
            return (View) tileView.getConstructor(Context.class, boolean.class, boolean.class, boolean.class, boolean.class)
                    .newInstance(ctx, false, true, false, false);
        } catch (Throwable t) {
            return (View) tileView.getConstructor(Context.class).newInstance(ctx);
        }
    }

    private View makeGridTile(Class<?> tileView) throws Exception {
        try {
            return (View) tileView.getConstructor(Context.class, boolean.class, boolean.class, boolean.class, boolean.class)
                    .newInstance(ctx, false, false, false, false);
        } catch (Throwable t) {
            return (View) tileView.getConstructor(Context.class).newInstance(ctx);
        }
    }

    private static Field findField(Class<?> c, String name) throws Exception {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try { Field f = k.getDeclaredField(name); f.setAccessible(true); return f; } catch (NoSuchFieldException ignored) { }
        }
        throw new NoSuchFieldException(name);
    }

    private static Method findOneArg(Class<?> c, String name) {
        for (Method m : c.getMethods()) if (m.getName().equals(name) && m.getParameterTypes().length == 1) return m;
        return null;
    }

    /** Removes from the pool and returns, for each slot, the first tile whose spec contains one of the keywords. */
    private static Object[] take(List<Object> pool, Method getSpec, Method getLabel, String[][] slots) {
        Object[] out = new Object[slots.length];
        for (int i = 0; i < slots.length; i++) {
            outer:
            for (Object t : pool) {
                String spec;
                try {
                    spec = String.valueOf(getSpec.invoke(t));
                    if (getLabel != null) { try { spec += " " + getLabel.invoke(t); } catch (Throwable ignored) { } }
                    spec = spec.toLowerCase(Locale.ROOT);
                } catch (Throwable e) { continue; }
                for (String k : slots[i]) {
                    if (spec.contains(k)) { out[i] = t; break outer; }
                }
            }
            if (out[i] != null) pool.remove(out[i]);
        }
        return out;
    }

    // ---------------- teardown ----------------

    private void detachViews() {
        if (floatIcons != null && floatIcons.getParent() instanceof ViewGroup) ((ViewGroup) floatIcons.getParent()).removeView(floatIcons);
        floatIcons = null;
        try {
            Class<?> qsTile = cl.loadClass("com.android.systemui.plugins.qs.QSTile");
            Class<?> callbackCls = cl.loadClass("com.android.systemui.plugins.qs.QSTile$Callback");
            Method setListening = qsTile.getMethod("setListening", Object.class, boolean.class);
            Method removeCallback = qsTile.getMethod("removeCallback", callbackCls);
            for (Record r : records) {
                try { setListening.invoke(r.tile, this, false); } catch (Throwable ignored) { }
                try { removeCallback.invoke(r.tile, r.callback); } catch (Throwable ignored) { }
            }
        } catch (Throwable t) { log("detach " + t); }
        records.clear();
        if (preDraw != null) { try { root.getViewTreeObserver().removeOnPreDrawListener(preDraw); } catch (Throwable ignored) { } preDraw = null; }
        if (brightnessBar != null) {
            try { brightnessBar.getClass().getMethod("setListening", boolean.class).invoke(brightnessBar, false); } catch (Throwable ignored) { }
            try { brightnessBar.getClass().getMethod("destroy").invoke(brightnessBar); } catch (Throwable ignored) { }
            brightnessBar = null;
        }
        if (cfgObserver != null) {
            try { ctx.getContentResolver().unregisterContentObserver(cfgObserver); } catch (Throwable ignored) { }
            cfgObserver = null;
        }
        removeAreas();
        if (brightnessObserver != null) {
            try { ctx.getContentResolver().unregisterContentObserver(brightnessObserver); } catch (Throwable ignored) { }
            brightnessObserver = null;
        }
        if (panelView != null) { root.removeView(panelView); panelView = null; }
    }

    // ---------------- header icons, expansion ----------------

    private LinearLayout buildIconRow(int side) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        // right edge of the gear glyph lines up with the right edge of the cards below
        row.setPadding(dp(24), 0, Math.max(0, side - dp(Config.ICON_GLYPH_INSET_DP)), 0);
        row.addView(icon("tw_ic_ab_edit_mtrl", new View.OnClickListener() { @Override public void onClick(View v) { openTileEditor(); }}));
        row.addView(icon("tw_ic_ab_power_mtrl", new View.OnClickListener() { @Override public void onClick(View v) {
            Object vm = QsPanelHook.sceneViewModel();
            try {
                if (vm == null) throw new IllegalStateException("scene view model not captured");
                vm.getClass().getMethod("launchPowerMenu").invoke(vm);
            } catch (Throwable t) { log("power " + t); }
        }}));
        row.addView(icon("tw_ic_ab_setting_mtrl", new View.OnClickListener() { @Override public void onClick(View v) {
            Object vm = QsPanelHook.sceneViewModel();
            try {
                if (vm == null) throw new IllegalStateException("scene view model not captured");
                vm.getClass().getMethod("launchSettings").invoke(vm);
            } catch (Throwable t) {
                try {
                    Intent i = new Intent(Settings.ACTION_SETTINGS);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(i);
                    collapsePanels();
                } catch (Throwable t2) { log("settings " + t2); }
            }
        }}));
        return row;
    }

    private ImageView icon(String drawableName, View.OnClickListener l) {
        ImageView iv = new ImageView(ctx);
        Drawable d = drawable(drawableName);
        if (d != null) iv.setImageDrawable(d);
        iv.setColorFilter(Color.WHITE);
        iv.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(21), dp(21));
        lp.leftMargin = dp(20);
        iv.setLayoutParams(lp);
        iv.setTranslationY(-dp(6));
        return iv;
    }

    /** Keeps the panel starting at the top of the header's date/buttons row. */
    private void trackHeader(final LinearLayout col) {
        final int id = ctx.getResources().getIdentifier("quick_qs_date_buttons", "id", PKG);
        if (id == 0) return;
        final int[] a = new int[2], b = new int[2];
        final Runnable apply = new Runnable() { @Override public void run() {
            try {
                View hdr = root.getRootView().findViewById(id);
                if (hdr == null || hdr.getHeight() == 0) return;
                hdr.getLocationInWindow(a); root.getLocationInWindow(b);
                int top = Math.max(0, a[1] - b[1]);
                if (col.getPaddingTop() != top) col.setPadding(0, top, 0, col.getPaddingBottom());
                if (iconRow != null) {
                    ViewGroup.LayoutParams hl = iconRow.getLayoutParams();
                    if (hl.height != hdr.getHeight()) { hl.height = hdr.getHeight(); iconRow.setLayoutParams(hl); }
                }
            } catch (Throwable ignored) { }
        }};
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int bt, int ol, int ot, int or, int ob) { apply.run(); }
        });
        root.post(apply);
    }

    /** Follows the shade's QS expansion (0 = collapsed, 1 = fully expanded) so the panel only shows when expanded. */
    private void installExpansion(final LinearLayout col) {
        try {
            Field f = adapter.getClass().getDeclaredField("_expansionFraction");
            f.setAccessible(true);
            flow = f.get(adapter);
            flowGet = flow.getClass().getMethod("getValue");
        } catch (Throwable t) {
            log("expansion flow unavailable, panel stays visible: " + t);
            return;
        }
        preDraw = new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                try {
                    Object v = flowGet.invoke(flow);
                    float e = v instanceof Number ? ((Number) v).floatValue() : 1f;
                    if (Math.abs(e - lastLogged) > 0.25f) { lastLogged = e; log("expansion=" + e); }
                    if (editing) {
                        if (e < 0.05f) { // shade closed: drop the Compose edit view and bring the panel back
                            editing = false;
                            for (int i = root.getChildCount() - 1; i >= 0; i--) if (root.getChildAt(i) != panelView) root.removeViewAt(i);
                            col.setVisibility(View.VISIBLE);
                        }
                        return true;
                    }
                    float a = clamp((e - 0.25f) / 0.75f);
                    col.setAlpha(a);
                    col.setVisibility(a <= 0.01f ? View.INVISIBLE : View.VISIBLE);
                } catch (Throwable ignored) { }
                return true;
            }
        };
        root.getViewTreeObserver().addOnPreDrawListener(preDraw);
    }

    // ---------------- swipe areas (B's own gesture system) ----------------

    @SuppressWarnings("unchecked")
    private void installAreas() {
        try {
            Class<?> rect = cl.loadClass("androidx.compose.ui.geometry.Rect");
            rectCtor = rect.getConstructor(float.class, float.class, float.class, float.class);
            aCollapsible = (Map<Object, Object>) fieldOf(adapter, "collapsibleAreas");
            aNonCollapsible = (Map<Object, Object>) fieldOf(adapter, "nonCollapsibleAreas");
            aSlidable = (Map<Object, Object>) fieldOf(adapter, "slidableAreas");
        } catch (Throwable t) {
            log("swipe areas unavailable: " + t);
            return;
        }
        areaSig = "";
        areaListener = new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() { try { updateAreas(); } catch (Throwable ignored) { } return true; }
        };
        root.getViewTreeObserver().addOnPreDrawListener(areaListener);
        root.post(new Runnable() { @Override public void run() { try { updateAreas(); } catch (Throwable ignored) { } } });
    }

    private static Object fieldOf(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private Object rect(float l, float t, float r, float b) throws Exception { return rectCtor.newInstance(l, t, r, b); }

    private void updateAreas() throws Exception {
        if (aCollapsible == null || pager == null || brightnessWrap == null || root.getWidth() == 0) return;
        int[] o = new int[2], p = new int[2], br = new int[2];
        root.getLocationOnScreen(o); pager.getLocationOnScreen(p); brightnessWrap.getLocationOnScreen(br);
        float L = o[0], T = o[1], R = L + root.getWidth(), B = T + root.getHeight();
        float pl = p[0], pt = p[1], pr = pl + pager.getWidth(), pb = pt + pager.getHeight();
        float bl = br[0], bt = br[1], brr = bl + brightnessWrap.getWidth(), bb = bt + brightnessWrap.getHeight();
        String sig = L + "," + T + "," + R + "," + B + "," + pl + "," + pt + "," + pr + "," + pb + "," + bt;
        if (sig.equals(areaSig)) return;
        areaSig = sig;
        aCollapsible.put("qsport", rect(L, T, R, B));              // swipe up anywhere collapses
        aNonCollapsible.put("qsport_brightness", rect(bl, bt, brr, bb)); // ...except on the brightness slider
        aSlidable.put("qsport_top", rect(L, T, R, pt));            // swipe sideways back to the notification panel
        aSlidable.put("qsport_bottom", rect(L, pb, R, B));         // (everything except the tile pager itself)
        aSlidable.put("qsport_left", rect(L, pt, pl, pb));
        aSlidable.put("qsport_right", rect(pr, pt, R, pb));
    }

    private void removeAreas() {
        if (areaListener != null) { try { root.getViewTreeObserver().removeOnPreDrawListener(areaListener); } catch (Throwable ignored) { } areaListener = null; }
        try {
            if (aCollapsible != null) aCollapsible.remove("qsport");
            if (aNonCollapsible != null) aNonCollapsible.remove("qsport_brightness");
            if (aSlidable != null) for (String k : new String[]{"qsport_top", "qsport_bottom", "qsport_left", "qsport_right"}) aSlidable.remove(k);
        } catch (Throwable ignored) { }
    }

    /** Swipe up: separate mode goes back to the notification panel (SecPanelSplitHelper state 1), otherwise the shade closes. */
    private void goToNotificationPanel() {
        try {
            Object helper = QsPanelHook.splitHelper();
            if (helper != null && (Boolean) helper.getClass().getMethod("isEnabled").invoke(helper)
                    && (Boolean) helper.getClass().getMethod("isQSState").invoke(helper)) {
                helper.getClass().getMethod("slide$1", int.class).invoke(helper, 1);
                return;
            }
        } catch (Throwable t) { log("back to notifications failed, collapsing: " + t); }
        collapsePanels();
    }

    /** Collapses the notification shade / QS panel (used after launching Settings and friends). */
    /** Closes the whole shade, then opens the module's One UI 6 style button editor over the current screen. */
    private void openTileEditor() {
        collapsePanels();
        uiHandler.postDelayed(new Runnable() { @Override public void run() {
            try {
                Intent i = new Intent();
                i.setClassName("com.qsport.oneui6qs", "com.qsport.TileEditorActivity");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                ctx.startActivity(i);
            } catch (Throwable t) { log("tile editor " + t); }
        }}, 350);
    }

    private void collapsePanels() {
        try {
            Object sbm = ctx.getSystemService("statusbar");
            sbm.getClass().getMethod("collapsePanels").invoke(sbm);
        } catch (Throwable t) { log("collapse " + t); }
    }

    private static float clamp(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

    // ---------------- brightness ----------------

    private FrameLayout buildBrightness() {
        FrameLayout wrap = new FrameLayout(ctx);
        wrap.setClipChildren(false);
        final SeekBar sb = new SeekBar(ctx);
        sb.setMax(255);
        sb.setSplitTrack(false);
        sb.setPadding(0, 0, 0, 0);
        Drawable prog = drawable("sec_brightness_progress_drawable");
        if (prog instanceof LayerDrawable) {
            LayerDrawable ld = (LayerDrawable) prog;
            int h = dp(Config.A_BRIGHTNESS_HEIGHT_DP);
            for (int i = 0; i < ld.getNumberOfLayers(); i++) ld.setLayerHeight(i, h);
        }
        if (prog != null) sb.setProgressDrawable(prog);
        sb.setMinimumHeight(dp(Config.A_BRIGHTNESS_HEIGHT_DP));
        sb.setThumb(null);
        sb.setBackground(null);
        brightness = sb;
        wrap.addView(sb, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final ImageView icon = new ImageView(ctx);
        int isz = dp(Config.A_BRIGHTNESS_ICON_DP);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(isz, isz, Gravity.START | Gravity.CENTER_VERTICAL);
        ilp.leftMargin = dp(Config.A_BRIGHTNESS_ICON_START_DP);
        icon.setLayoutParams(ilp);
        icon.setClickable(false);
        wrap.addView(icon);

        ImageView more = new ImageView(ctx);
        Drawable dots3 = drawable("ic_menu_more_ellipsis");
        if (dots3 != null) more.setImageDrawable(dots3);
        more.setColorFilter(Color.WHITE);
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.END | Gravity.CENTER_VERTICAL);
        mlp.rightMargin = dp(12);
        more.setLayoutParams(mlp);
        more.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            try {
                Intent i = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                collapsePanels();
            } catch (Throwable t) { log("brightness more " + t); }
        }});
        wrap.addView(more);

        final android.content.ContentResolver cr = ctx.getContentResolver();
        final Runnable refreshIcon = new Runnable() { @Override public void run() {
            if (icon.getDrawable() == null) {
                Drawable d = drawable("ic_brightness2"); // Samsung's sun, same one the notification panel slider uses
                if (d == null) d = drawable("ic_brightness_full");
                if (d != null) icon.setImageDrawable(d);
            }
            icon.setColorFilter(sb.getProgress() > 40 ? 0xFF1F1F1F : Color.WHITE);
        }};
        try { sb.setProgress(Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)); } catch (Throwable ignored) { }
        refreshIcon.run();
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                refreshIcon.run();
                if (!fromUser) return;
                try {
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(1, p));
                } catch (Throwable t) { log("brightness " + t); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        brightnessObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean selfChange) {
                try { sb.setProgress(Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)); } catch (Throwable ignored) { }
            }
        };
        try { cr.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, brightnessObserver); } catch (Throwable ignored) { }
        return wrap;
    }

    // ---------------- helpers ----------------

    /** The quick settings panel is always dark, whatever the system theme is. It has its own colors and only borrows the dark color of the notification cards. */
    private int cardColor() {
        return colorRes("notification_material_background_color_dark", 0x4D000000);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(Config.CARD_RADIUS_DP));
        g.setColor(cardColor());
        c.setBackground(g);
        c.setPadding(0, 0, 0, dp(2));
        return c;
    }

    private LinearLayout.LayoutParams lp(int l, int topDp, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.leftMargin = l; p.rightMargin = r; p.topMargin = dp(topDp); p.bottomMargin = b;
        return p;
    }

    private Drawable drawable(String name) {
        try {
            Resources r = ctx.getResources();
            int id = r.getIdentifier(name, "drawable", PKG);
            return id == 0 ? null : r.getDrawable(id, ctx.getTheme()).mutate();
        } catch (Throwable t) { return null; }
    }

    private int dimen(String name, int fallbackDp) {
        try {
            Resources r = ctx.getResources();
            int id = r.getIdentifier(name, "dimen", PKG);
            if (id != 0) return r.getDimensionPixelSize(id);
        } catch (Throwable ignored) { }
        return dp(fallbackDp);
    }

    private GridConfig loadConfig() {
        try {
            Bundle b = ctx.getContentResolver().call(GridConfig.URI, "get", null, null);
            if (b != null) lastCfg = GridConfig.fromJson(b.getString("json", ""));
        } catch (Throwable t) { log("config unavailable, using last one: " + t); }
        return lastCfg;
    }

    /** Tells the QSPort6 app which tiles exist (for its editor). Sent now and again once the tile states are known. */
    private void schedulePublish(final List<Object> tiles, final Method getSpec, final Method getState) {
        publishTiles(tiles, getSpec, getState);
        uiHandler.postDelayed(new Runnable() { @Override public void run() { publishTiles(tiles, getSpec, getState); } }, 2500);
        collectExtraTiles(tiles, getSpec, getState);
    }

    private static final java.util.List<org.json.JSONObject> extraTiles = new java.util.ArrayList<>();
    private static boolean extrasCollected;
    private static final java.util.Set<String> addedSpecs = new java.util.HashSet<>();

    private static boolean sameSpec(String a, String b) {
        if (a.startsWith("custom(") && b.startsWith("custom(")) {
            android.content.ComponentName x = android.content.ComponentName.unflattenFromString(a.substring(7, a.length() - 1));
            android.content.ComponentName y = android.content.ComponentName.unflattenFromString(b.substring(7, b.length() - 1));
            return x != null && x.equals(y);
        }
        return a.equals(b);
    }

    /** Every tile System UI or an app offers that is not on the panel yet, for the editor. Done once per process. */
    private void collectExtraTiles(final List<Object> tiles, final Method getSpec, final Method getState) {
        if (extrasCollected) return;
        extrasCollected = true;
        try {
            java.util.Set<String> current = new java.util.HashSet<>();
            for (Object t : tiles) current.add(String.valueOf(getSpec.invoke(t)));
            java.util.LinkedHashSet<String> stock = new java.util.LinkedHashSet<>();
            for (String res : new String[]{"sec_quick_settings_tiles_stock", "sec_quick_settings_tiles_default"}) {
                int id = ctx.getResources().getIdentifier(res, "string", PKG);
                if (id != 0) for (String s : ctx.getString(id).split(",")) stock.add(s.trim());
            }
            final Method create = host.getClass().getMethod("createTile", String.class);
            final java.util.Map<String, Object> made = new java.util.LinkedHashMap<>();
            for (String spec : stock) {
                if (spec.isEmpty() || current.contains(spec)) continue;
                try {
                    Object tile = create.invoke(host, spec);
                    if (tile == null) continue;
                    made.put(spec, tile);
                    tile.getClass().getMethod("refreshState").invoke(tile);
                } catch (Throwable ignored) { }
            }
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            for (android.content.pm.ResolveInfo ri : pm.queryIntentServices(new Intent("android.service.quicksettings.action.QS_TILE"), 0)) {
                try {
                    String spec = "custom(" + new android.content.ComponentName(ri.serviceInfo.packageName, ri.serviceInfo.name).flattenToShortString() + ")";
                    org.json.JSONObject o = new org.json.JSONObject().put("spec", spec).put("extra", true)
                            .put("label", String.valueOf(ri.serviceInfo.loadLabel(pm)));
                    Bitmap bmp = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888);
                    Drawable icon = ri.serviceInfo.loadIcon(pm).mutate();
                    icon.setBounds(0, 0, 72, 72);
                    icon.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
                    icon.draw(new Canvas(bmp));
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
                    extraTiles.add(o.put("icon", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)));
                } catch (Throwable ignored) { }
            }
            uiHandler.postDelayed(new Runnable() { @Override public void run() {
                for (java.util.Map.Entry<String, Object> e : made.entrySet()) {
                    try {
                        Object tile = e.getValue();
                        Object st = getState.invoke(tile);
                        CharSequence label = null;
                        if (mLabel != null) { try { label = (CharSequence) mLabel.invoke(tile); } catch (Throwable ignored) { } }
                        org.json.JSONObject o = new org.json.JSONObject().put("spec", e.getKey()).put("extra", true)
                                .put("label", label == null ? e.getKey() : label.toString());
                        String icon = st == null ? "" : iconPng(st);
                        if (!icon.isEmpty()) o.put("icon", icon);
                        extraTiles.add(o);
                        tile.getClass().getMethod("destroy").invoke(tile);
                    } catch (Throwable ignored) { }
                }
                log("extra tiles: " + extraTiles.size());
                publishTiles(tiles, getSpec, getState);
            }}, 2000);
        } catch (Throwable t) { log("extra tiles " + t); }
    }

    /** Adds tiles the user moved into the panel in the editor to System UI's own tile list. */
    private void addMissingTiles(GridConfig cfg) {
        try {
            @SuppressWarnings("unchecked")
            List<String> specs = (List<String>) host.getClass().getMethod("getSpecs").invoke(host);
            List<String> next = new java.util.ArrayList<>(specs);
            int id = ctx.getResources().getIdentifier("sec_quick_settings_tiles_stock", "string", PKG);
            String stock = id == 0 ? "" : "," + ctx.getString(id) + ",";
            for (String s : cfg.order) {
                if (cfg.hidden.contains(s) || !(s.startsWith("custom(") || stock.contains("," + s + ","))) continue;
                boolean there = false;
                for (String have : next) if (sameSpec(have, s)) there = true;
                if (!there && addedSpecs.add(s)) next.add(s);
            }
            if (next.size() == specs.size()) return;
            host.getClass().getMethod("changeTilesByUser", List.class, List.class).invoke(host, specs, next);
            log("added tiles: " + (next.size() - specs.size()));
        } catch (Throwable t) { log("add tiles " + t); }
    }

    private void publishTiles(List<Object> tiles, Method getSpec, Method getState) {
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (Object t : tiles) {
                try {
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("spec", String.valueOf(getSpec.invoke(t)));
                    Object st = getState.invoke(t);
                    CharSequence label = null;
                    if (mLabel != null) { try { label = (CharSequence) mLabel.invoke(t); } catch (Throwable ignored) { } }
                    if (label == null && st != null) { try { label = (CharSequence) st.getClass().getField("label").get(st); } catch (Throwable ignored) { } }
                    o.put("label", label == null ? o.getString("spec") : label.toString());
                    String icon = st == null ? "" : iconPng(st);
                    if (!icon.isEmpty()) o.put("icon", icon);
                    arr.put(o);
                } catch (Throwable ignored) { }
            }
            for (org.json.JSONObject extra : extraTiles) {
                boolean current = false;
                for (int i = 0; i < arr.length(); i++) if (sameSpec(arr.getJSONObject(i).getString("spec"), extra.getString("spec"))) current = true;
                if (!current) arr.put(extra);
            }
            final Bundle extras = new Bundle();
            extras.putString("tiles", arr.toString());
            new Thread(new Runnable() { @Override public void run() {
                try { ctx.getContentResolver().call(GridConfig.URI, "publishTiles", null, extras); }
                catch (Throwable t) { log("publish tiles " + t); }
            }}).start();
        } catch (Throwable t) { log("publish tiles " + t); }
    }

    private String iconPng(Object state) {
        try {
            Object icon = state.getClass().getField("icon").get(state);
            if (icon == null) {
                Object sup = state.getClass().getField("iconSupplier").get(state);
                if (sup instanceof java.util.function.Supplier) icon = ((java.util.function.Supplier<?>) sup).get();
            }
            if (icon == null) return "";
            Drawable d = (Drawable) icon.getClass().getMethod("getDrawable", Context.class).invoke(icon, ctx);
            if (d == null) return "";
            d = d.mutate();
            int size = 72;
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            d.setBounds(0, 0, size, size);
            d.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
            d.draw(c);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) { return ""; }
    }

    private Resources nightRes;

    /** Colors always come from the dark (night) resources of System UI. */
    private int colorRes(String name, int fallback) {
        try {
            if (nightRes == null) {
                Configuration c = new Configuration(ctx.getResources().getConfiguration());
                c.uiMode = (c.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;
                nightRes = ctx.createConfigurationContext(c).getResources();
            }
            int id = nightRes.getIdentifier(name, "color", PKG);
            return id == 0 ? fallback : nightRes.getColor(id, null);
        } catch (Throwable t) { return fallback; }
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics());
    }

    private View dot(boolean selected) {
        View v = new View(ctx);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(Color.WHITE);
        v.setBackground(d);
        v.setAlpha(selected ? 1f : 0.35f);
        return v;
    }

    static void log(String s) { XposedBridge.log(Config.TAG + " " + s); }

    // ---------------- custom views ----------------

    /** Wide (icon left, label + secondary label right) or mini tile built from a tile's state. */
    private final class PillTile extends LinearLayout {
        private final boolean wide;
        private final FrameLayout circle;
        private final ImageView iconView;
        private final TextView label, second;
        private final GradientDrawable circleBg = new GradientDrawable();

        PillTile(Context c, boolean wide) {
            super(c);
            this.wide = wide;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setClickable(true);
            if (wide) {
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(Config.WIDE_TILE_RADIUS_DP));
                bg.setColor(cardColor());
                setBackground(bg);
                setPadding(dp(10), 0, dp(12), 0);
            }
            int size = dp(wide ? 50 : 34);
            circleBg.setShape(GradientDrawable.OVAL);
            circle = new FrameLayout(c);
            circle.setBackground(circleBg);
            iconView = new ImageView(c);
            int pad = dp(wide ? 6 : 7);
            iconView.setPadding(pad, pad, pad, pad);
            circle.addView(iconView, new FrameLayout.LayoutParams(size, size));
            addView(circle, new LinearLayout.LayoutParams(size, size));

            LinearLayout texts = new LinearLayout(c);
            texts.setOrientation(VERTICAL);
            texts.setGravity(Gravity.CENTER_VERTICAL);
            label = new TextView(c);
            label.setTextColor(Color.WHITE);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, wide ? 14 : 13);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            texts.addView(label);
            second = new TextView(c);
            second.setTextColor(0xB3FFFFFF);
            second.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            second.setSingleLine(true);
            second.setEllipsize(TextUtils.TruncateAt.END);
            second.setVisibility(GONE);
            texts.addView(second);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(wide ? 12 : 10);
            addView(texts, tlp);
        }

        private View nativeView;
        private View nativeIconFrame;
        private float downX = -1;
        private boolean hasMenu = true;

        @Override public boolean dispatchTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) downX = ev.getX();
            return super.dispatchTouchEvent(ev);
        }

        boolean opensMenu() {
            float x = downX;
            downX = -1; // accessibility and keyboard clicks have no touch position: toggle
            return wide && hasMenu && x >= 0 && (x < circle.getLeft() - dp(10) || x > circle.getRight() + dp(6));
        }

        void attachNative(View nv) {
            nativeView = nv;
            nv.setAlpha(0f);
            nv.setClickable(false);
            nv.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            addView(nv, new LinearLayout.LayoutParams(0, 0)); // laid out below, stays out of the pill's own layout
            try {
                java.lang.reflect.Field f = findField(nv.getClass(), "mIconFrame");
                nativeIconFrame = (View) f.get(nv);
            } catch (Throwable t) { nativeIconFrame = null; }
        }

        /** Triggers the stock tile's click / long click. Returns false if that is not possible. */
        boolean nativeClick(boolean longClick) {
            try {
                if (nativeIconFrame == null) return false;
                return longClick ? nativeIconFrame.performLongClick() : nativeIconFrame.performClick();
            } catch (Throwable t) { log("native click " + t); return false; }
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent ev) { return true; }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (nativeView != null) { // give the invisible native tile real bounds so animations can start from it
                nativeView.measure(MeasureSpec.makeMeasureSpec(r - l, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(b - t, MeasureSpec.EXACTLY));
                nativeView.layout(0, 0, r - l, b - t);
            }
        }

        private int lastTint = 0;

        private void tintIcon(int color) {
            if (color == lastTint) return;
            lastTint = color;
            iconView.setColorFilter(color);
            Paint paint = new Paint();
            paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            iconView.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
        }

        void update(Object state) {
            try {
                int st = state.getClass().getField("state").getInt(state);
                CharSequence l = (CharSequence) state.getClass().getField("label").get(state);
                CharSequence s2 = (CharSequence) state.getClass().getField("secondaryLabel").get(state);
                Object icon = state.getClass().getField("icon").get(state);
                if (icon == null) {
                    try {
                        Object sup = state.getClass().getField("iconSupplier").get(state);
                        if (sup instanceof java.util.function.Supplier) icon = ((java.util.function.Supplier<?>) sup).get();
                    } catch (Throwable ignored) { }
                }
                boolean active = st == 2;
                boolean unavailable = st == 0;
                circleBg.setColor(active ? colorRes("qs_tile_round_background_on", 0xE6FFFFFF)
                        : colorRes("qs_tile_round_background_off", 0x33FFFFFF));
                label.setText(l);
                if (wide && !TextUtils.isEmpty(s2)) { second.setText(s2); second.setVisibility(VISIBLE); }
                else second.setVisibility(GONE);
                Drawable d = null;
                if (icon != null) d = (Drawable) icon.getClass().getMethod("getDrawable", Context.class).invoke(icon, getContext());
                if (d == null) d = drawable("ic_cast"); // e.g. Smart view reports no icon
                if (d != null) iconView.setImageDrawable(d.mutate());
                tintIcon(active ? 0xFF1F1F1F : Color.WHITE);
                setAlpha(unavailable ? 0.4f : 1f);
            } catch (Throwable t) { log("pill update " + t); }
        }
    }

    /** One page of tiles; measure/layout is One UI 6 TileLayout math, spread evenly across the card. */
    private final class TileGrid extends ViewGroup {
        private final int cols, rows, height;
        private int cellW, cellH, marginH, marginV;

        TileGrid(Context c, int cols, int rows, int height) {
            super(c);
            this.cols = cols; this.rows = rows; this.height = height;
            setClipChildren(false); setClipToPadding(false);
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            cellW = dp(Config.A_TILE_WIDTH_DP);
            cellH = dp(Config.GRID_CELL_HEIGHT_DP) - cellShrink;
            if (w > 0 && cellW * cols > w) cellW = w / cols; // narrow screen: every column gets an equal share
            marginV = Math.max(0, (height - cellH * rows) / (rows + 1));
            marginH = Math.max(0, (w - cellW * cols) / (cols + 1));
            int cw = MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY);
            int ch = MeasureSpec.makeMeasureSpec(cellH, MeasureSpec.EXACTLY);
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(cw, ch);
            setMeasuredDimension(w, height);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int n = Math.min(getChildCount(), rows * cols);
            for (int i = 0; i < n; i++) {
                int row = i / cols, c = i % cols;
                int top = (cellH + marginV) * row + marginV;
                int cc = rtl ? cols - c - 1 : c;
                int left = marginH + (cellW + marginH) * cc;
                getChildAt(i).layout(left, top, left + cellW, top + getChildAt(i).getMeasuredHeight());
            }
        }
    }

    /** Vertical column that turns an upward swipe anywhere (except on the brightness slider) into "collapse the shade". */
    private final class SwipeCol extends LinearLayout {
        private float x0, y0;
        private boolean tracking, taken;
        private final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();

        PanelScroll scroll;
        private boolean canSwipeUp = true;

        SwipeCol(Context c) { super(c); }

        @Override protected void onConfigurationChanged(Configuration cfg) {
            super.onConfigurationChanged(cfg);
            if (cfg.orientation != builtOrientation) {
                uiHandler.removeCallbacks(rebuildNow);
                uiHandler.post(rebuildNow);
            }
        }

        private boolean onBrightness(MotionEvent ev) {
            if (brightnessWrap == null) return false;
            int[] o = new int[2];
            brightnessWrap.getLocationOnScreen(o);
            float x = ev.getRawX(), y = ev.getRawY();
            return x >= o[0] && x <= o[0] + brightnessWrap.getWidth() && y >= o[1] && y <= o[1] + brightnessWrap.getHeight();
        }

        private boolean released;

        /** Claim the touch up front so the shade cannot close itself from a swipe that starts on a tile or card. */
        @Override public boolean dispatchTouchEvent(MotionEvent ev) {
            int a = ev.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                released = false;
                if ((scroll == null || !scroll.canScrollVertically(1)) && !onBrightness(ev)) getParent().requestDisallowInterceptTouchEvent(true);
            } else if (a == MotionEvent.ACTION_MOVE && !released) {
                float dx = Math.abs(ev.getRawX() - x0), dy = Math.abs(ev.getRawY() - y0);
                if (dx > slop && dx > dy && !onPager(this, ev)) { released = true; getParent().requestDisallowInterceptTouchEvent(false); }
            }
            return super.dispatchTouchEvent(ev);
        }

        private boolean onPager(View v, MotionEvent ev) {
            if (v instanceof android.widget.HorizontalScrollView) {
                android.graphics.Rect r = new android.graphics.Rect();
                return v.getGlobalVisibleRect(r) && r.contains((int) ev.getRawX(), (int) y0);
            }
            if (v instanceof ViewGroup) {
                for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (onPager(((ViewGroup) v).getChildAt(i), ev)) return true;
            }
            return false;
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = ev.getRawX(); y0 = ev.getRawY(); taken = false;
                    // swipe up only leaves the panel once it is scrolled to the bottom
                    canSwipeUp = scroll == null || !scroll.canScrollVertically(1);
                    tracking = canSwipeUp && !onBrightness(ev);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (tracking && !taken) {
                        float dy = ev.getRawY() - y0, dx = Math.abs(ev.getRawX() - x0);
                        if (-dy > slop && -dy > dx * 1.2f) { taken = true; return true; }
                    }
                    break;
                default: break;
            }
            return false;
        }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            if (taken) {
                int a = ev.getActionMasked();
                if (a == MotionEvent.ACTION_UP) {
                    if (y0 - ev.getRawY() > dp(48)) goToNotificationPanel();
                    taken = false;
                } else if (a == MotionEvent.ACTION_CANCEL) taken = false;
                return true;
            }
            return super.onTouchEvent(ev);
        }
    }

    /** Vertical scroller, limited to the space left on screen below the header row. */
    private final class PanelScroll extends android.widget.ScrollView {
        private final View column;
        private float downY;

        PanelScroll(Context c, View column) {
            super(c);
            this.column = column;
            setVerticalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int navBar = 0;
            android.view.WindowInsets in = getRootWindowInsets();
            if (in != null) navBar = in.getStableInsetBottom();
            int header = iconRow == null ? dp(40) : iconRow.getVisibility() == GONE ? 0 : Math.max(dp(40), iconRow.getMeasuredHeight());
            android.util.DisplayMetrics real = new android.util.DisplayMetrics();
            ((android.view.WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(real);
            int max = real.heightPixels - column.getPaddingTop() - header - navBar;
            if (MeasureSpec.getMode(hSpec) != MeasureSpec.UNSPECIFIED) max = Math.min(max, MeasureSpec.getSize(hSpec));
            super.onMeasure(wSpec, MeasureSpec.makeMeasureSpec(Math.max(0, max), MeasureSpec.AT_MOST));
        }

        // portrait never scrolls: if the cards do not fit, show one tile row less (more pages) instead
        private boolean portrait() {
            return builtRows < 4 && !portraitOverflow && getResources().getConfiguration().orientation != Configuration.ORIENTATION_LANDSCAPE;
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent ev) { return !portrait() && super.onInterceptTouchEvent(ev); }

        @Override public boolean onTouchEvent(MotionEvent ev) { return !portrait() && super.onTouchEvent(ev); }

        @Override public boolean canScrollVertically(int direction) { return !portrait() && super.canScrollVertically(direction); }

        @Override public boolean dispatchTouchEvent(MotionEvent ev) {
            // keep the shade from stealing drags that should scroll the panel
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downY = ev.getY();
                if (canScrollVertically(1)) getParent().requestDisallowInterceptTouchEvent(true);
            } else if (ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                if (ev.getY() > downY && canScrollVertically(-1)) getParent().requestDisallowInterceptTouchEvent(true);
            }
            return super.dispatchTouchEvent(ev);
        }
    }

    /** Horizontal pager: flick to change page, otherwise snaps to the nearest one. */
    private static final class Pager extends HorizontalScrollView {
        private int pageCount = 1;
        private LinearLayout dotsRow;
        private int current;
        private boolean flung;
        private float downX, downY;

        Pager(Context c) {
            super(c);
            setHorizontalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setFillViewport(false);
        }

        void setPages(int count, LinearLayout dots) { pageCount = Math.max(1, count); dotsRow = dots; }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            post(new Runnable() { @Override public void run() { scrollTo(current * getWidth(), 0); } });
        }

        /** Every page is exactly as wide as the pager, set before measuring so a rotation cannot leave a stale width. */
        @Override protected void onMeasure(int wSpec, int hSpec) {
            int width = MeasureSpec.getSize(wSpec);
            ViewGroup pages = (ViewGroup) getChildAt(0);
            if (pages != null && width > 0) {
                for (int i = 0; i < pages.getChildCount(); i++) {
                    View page = pages.getChildAt(i);
                    if (page.getLayoutParams().width != width) {
                        page.getLayoutParams().width = width;
                        page.forceLayout();
                        pages.forceLayout();
                    }
                }
            }
            super.onMeasure(wSpec, hSpec);
        }

        private void goTo(int page) {
            int w = Math.max(1, getWidth());
            current = Math.min(pageCount - 1, Math.max(0, page));
            smoothScrollTo(current * w, 0);
            if (dotsRow != null) for (int i = 0; i < dotsRow.getChildCount(); i++) dotsRow.getChildAt(i).setAlpha(i == current ? 1f : 0.35f);
        }

        @Override public void fling(int velocityX) {
            flung = true;
            int w = Math.max(1, getWidth());
            int near = Math.round(getScrollX() / (float) w);
            if (Math.abs(velocityX) > 250) goTo(velocityX > 0 ? Math.max(near, current) + (near == current ? 1 : 0) : Math.min(near, current) - (near == current ? 1 : 0));
            else goTo(near);
        }

        @Override public boolean dispatchTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) { downX = ev.getX(); downY = ev.getY(); }
            else if (ev.getActionMasked() == MotionEvent.ACTION_MOVE && getParent() != null) {
                float dx = Math.abs(ev.getX() - downX), dy = Math.abs(ev.getY() - downY);
                if (dx > dy * 1.2f && dx > 12) getParent().requestDisallowInterceptTouchEvent(true);
            }
            return super.dispatchTouchEvent(ev);
        }

        @Override public boolean onTouchEvent(MotionEvent ev) {
            int a = ev.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { flung = false; current = Math.round(getScrollX() / (float) Math.max(1, getWidth())); }
            boolean r = super.onTouchEvent(ev);
            if ((a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) && !flung) {
                goTo(Math.round(getScrollX() / (float) Math.max(1, getWidth())));
                return true;
            }
            return r;
        }
    }
}
