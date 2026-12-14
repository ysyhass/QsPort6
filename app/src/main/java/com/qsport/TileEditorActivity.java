package com.qsport;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Port of the One UI 6 (Android 14) quick settings button editor (SecQSCustomizer).
 * Same structure and metrics as the original: summary text, rounded "active" area with a paged grid,
 * "Available buttons" sheet, Reset / Done row. Touch and hold a button to drag it between the areas or
 * to another position; holding at the left or right edge of an area flips the page.
 * Every change is saved instantly and System UI rebuilds the panel live.
 */
public class TileEditorActivity extends Activity {

    private static final class Tile {
        String spec, label;
        Bitmap icon;
        boolean extra;
        LinearLayout view;
        FrameLayout circle;
        TextView labelView;
    }

    private SharedPreferences prefs;
    private GridConfig cfg;
    private final List<Tile> all = new ArrayList<>();
    private final List<Tile> active = new ArrayList<>();
    private final List<Tile> avail = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private ContentObserver tilesObserver;

    private LinearLayout root, activeZone, availZone;
    private TileGrid activeGrid, availGrid;
    private PageDots activeDots, availDots;
    private TextView gridPill;

    // drag state
    private Tile dragging;
    private float lastX, lastY;
    private TileGrid flipGrid;
    private int flipDir;

    private int dp(float v) { return Ui.dp(this, v); }
    private int color(int res) { return getColor(res); }

    /** The editor is part of the quick settings panel, so it is always dark too. */
    @Override
    protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration c = new android.content.res.Configuration(base.getResources().getConfiguration());
        c.uiMode = (c.uiMode & ~android.content.res.Configuration.UI_MODE_NIGHT_MASK) | android.content.res.Configuration.UI_MODE_NIGHT_YES;
        super.attachBaseContext(base.createConfigurationContext(c));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        blurWindow();
        Motion.popIn(getWindow().getDecorView().findViewById(android.R.id.content), 1.05f);
        prefs = getSharedPreferences(GridConfig.PREFS, MODE_PRIVATE);
        load();
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        tilesObserver = new ContentObserver(main) {
            @Override public void onChange(boolean selfChange) {
                if (dragging != null) return;
                load();
                build();
            }
        };
        try { getContentResolver().registerContentObserver(GridConfig.TILES_URI, false, tilesObserver); } catch (Throwable ignored) { }
    }

    @Override
    protected void onPause() {
        super.onPause();
        cancelFlip();
        if (tilesObserver != null) {
            try { getContentResolver().unregisterContentObserver(tilesObserver); } catch (Throwable ignored) { }
            tilesObserver = null;
        }
    }

    // ---------------- data ----------------

    private void load() {
        cfg = GridConfig.load(prefs);
        all.clear();
        active.clear();
        avail.clear();
        List<Tile> published = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(GridConfig.KEY_TILES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Tile t = new Tile();
                t.spec = o.getString("spec");
                t.label = o.optString("label", t.spec);
                t.extra = o.optBoolean("extra");
                String icon = o.optString("icon", "");
                if (!icon.isEmpty()) {
                    byte[] raw = Base64.decode(icon, Base64.NO_WRAP);
                    t.icon = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                }
                published.add(t);
            }
        } catch (Throwable ignored) { }
        all.addAll(cfg.arrange(published, new GridConfig.Key<Tile>() { @Override public String spec(Tile t) { return t.spec; } }, false));
        for (Tile t : all) (cfg.hidden.contains(t.spec) || (t.extra && !cfg.order.contains(t.spec)) ? avail : active).add(t);
    }

    /** Saves right away; System UI is told through the content provider and rebuilds the panel. */
    private void save() {
        cfg.order.clear();
        cfg.hidden.clear();
        for (Tile t : active) cfg.order.add(t.spec);
        for (Tile t : avail) { cfg.order.add(t.spec); cfg.hidden.add(t.spec); }
        cfg.save(prefs);
        getContentResolver().notifyChange(GridConfig.URI, null);
    }

    // ---------------- ui ----------------

    private void build() {
        cancelFlip();
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setClipChildren(false);

        // summary (qs_customize_panel_summary)
        FrameLayout summaryRow = new FrameLayout(this);
        TextView summary = Ui.text(this, "Touch and hold to move buttons.", 15, Color.WHITE);
        summary.setGravity(Gravity.CENTER);
        summary.setSingleLine(true);
        summary.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        summaryRow.addView(summary, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER));
        root.addView(summaryRow, new LinearLayout.LayoutParams(Ui.MATCH, dp(land() ? 36 : 50)));
        summaryRow.setPadding(dp(16), 0, dp(16), 0);

        if (all.isEmpty()) {
            TextView empty = Ui.text(this, "No buttons yet. Enable the module in LSPosed, restart System UI and pull down "
                    + "the quick settings panel once. This screen fills in by itself.", 14, Color.WHITE);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(40), dp(40), dp(40), dp(40));
            root.addView(empty, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
            root.addView(buttonRow(), new LinearLayout.LayoutParams(Ui.MATCH, dp(38)));
            setContentView(root);
            return;
        }

        // button grid shortcut, the original keeps it in the panel menu
        gridPill = Ui.bold(Ui.text(this, gridLabel(), 12, Color.WHITE));
        gridPill.setGravity(Gravity.CENTER);
        gridPill.setPadding(dp(12), dp(5), dp(12), dp(5));
        gridPill.setBackground(ripple(0x26FFFFFF, 14));
        gridPill.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showGridDialog(); } });
        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.END | Gravity.CENTER_VERTICAL);
        summaryRow.addView(gridPill, pillLp);
        summary.setPadding(dp(64), 0, dp(64), 0);

        // container (customize_container)
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(land() ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        container.setClipChildren(false);
        root.addView(container, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));

        int activeBg = Color.TRANSPARENT;
        int availBg = Color.TRANSPARENT;

        // active area: rounded top, pager, rounded bottom with the page indicator
        activeZone = new LinearLayout(this);
        activeZone.setOrientation(LinearLayout.VERTICAL);
        View activeTop = new View(this);
        activeTop.setBackground(corners(activeBg, 22, 22, 0, 0));
        LinearLayout.LayoutParams zoneLp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 3f);
        zoneLp.leftMargin = zoneLp.rightMargin = dp(12);
        activeZone.addView(activeTop, new LinearLayout.LayoutParams(Ui.MATCH, dp(20)));

        activeGrid = new TileGrid(this, active, false);
        activeGrid.setBackgroundColor(activeBg);
        activeZone.addView(activeGrid, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));

        LinearLayout activeIndicator = new LinearLayout(this);
        activeIndicator.setGravity(Gravity.CENTER);
        activeIndicator.setBackground(corners(activeBg, 0, 0, 22, 22));
        activeDots = new PageDots(this, 0xFFFFFFFF, 0x66FFFFFF);
        activeIndicator.addView(activeDots, new LinearLayout.LayoutParams(Ui.MATCH, dp(20)));
        activeZone.addView(activeIndicator, new LinearLayout.LayoutParams(Ui.MATCH, dp(20)));
        if (land()) { zoneLp.width = 0; zoneLp.height = Ui.MATCH; zoneLp.weight = 1f; }
        container.addView(activeZone, zoneLp);

        // hairline between the active buttons and the available ones
        View divider = new View(this);
        divider.setBackgroundColor(0x40BDBDBD);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(Ui.MATCH, Math.max(1, dp(1)));
        divLp.leftMargin = divLp.rightMargin = dp(24);
        divLp.topMargin = dp(4);
        if (land()) { // side by side: the divider stands between the halves
            divLp = new LinearLayout.LayoutParams(Math.max(1, dp(1)), Ui.MATCH);
            divLp.topMargin = divLp.bottomMargin = dp(24);
        }
        container.addView(divider, divLp);

        // available area: full width sheet with rounded top
        availZone = new LinearLayout(this);
        availZone.setOrientation(LinearLayout.VERTICAL);
        TextView availTitle = Ui.text(this, "Available buttons", 12, Color.WHITE);
        availTitle.setGravity(Gravity.CENTER);
        availTitle.setBackground(corners(availBg, 22, 22, 0, 0));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(Ui.MATCH, dp(land() ? 30 : 45));
        titleLp.topMargin = 0;
        availZone.addView(availTitle, titleLp);

        availGrid = new TileGrid(this, avail, true);
        availGrid.setBackgroundColor(availBg);
        availZone.addView(availGrid, new LinearLayout.LayoutParams(Ui.MATCH, cellHeightPx() * 2)); // always two rows

        LinearLayout availIndicator = new LinearLayout(this);
        availIndicator.setBackgroundColor(availBg);
        availDots = new PageDots(this, 0xFFFFFFFF, 0x66FFFFFF);
        availIndicator.addView(availDots, new LinearLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        availZone.addView(availIndicator, new LinearLayout.LayoutParams(Ui.MATCH, dp(12)));
        availZone.addView(buttonRow(), new LinearLayout.LayoutParams(Ui.MATCH, dp(46)));
        LinearLayout.LayoutParams availLp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
        availLp.leftMargin = availLp.rightMargin = dp(12);
        availLp.bottomMargin = dp(8);
        if (land()) { availLp.width = 0; availLp.weight = 1f; }
        container.addView(availZone, availLp);

        activeGrid.setListener(new PageListener() {
            @Override public void onPages(int count, int page) { activeDots.set(count, page); }
        });
        availGrid.setListener(new PageListener() {
            @Override public void onPages(int count, int page) { availDots.set(count, page); }
        });

        for (Tile t : all) {
            if (t.view == null) makeCell(t);
            styleCell(t, active.contains(t));
        }
        activeGrid.refresh(false);
        availGrid.refresh(false);

        root.setOnDragListener(new View.OnDragListener() {
            @Override public boolean onDrag(View v, DragEvent e) { return handleDrag(e); }
        });
        root.setAlpha(0f);
        setContentView(root);
        root.animate().alpha(1f).setDuration(180).start();
    }

    private String gridLabel() { return cfg.cols + " × " + cfg.rows; }

    /** Bottom row with Reset and Done (qs_customize_panel_buttons). */
    private View buttonRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(24), 0, dp(24), 0);
        int fg = Color.WHITE;

        TextView reset = bottomButton("Reset", fg);
        reset.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { confirmReset(); } });
        row.addView(reset, new LinearLayout.LayoutParams(0, Ui.MATCH, 1f));

        View div = new View(this);
        div.setBackgroundColor(color(R.color.qs_edit_panel_button_divider_color));
        row.addView(div, new LinearLayout.LayoutParams(dp(1), dp(16)));

        TextView done = bottomButton("Done", fg);
        done.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        row.addView(done, new LinearLayout.LayoutParams(0, Ui.MATCH, 1f));
        return row;
    }

    private TextView bottomButton(String label, int fg) {
        TextView t = Ui.bold(Ui.text(this, label, 16, fg));
        t.setGravity(Gravity.CENTER);
        t.setBackground(ripple(Color.TRANSPARENT, 22));
        t.setClickable(true);
        return t;
    }

    /** Same blur as the quick settings panel (Samsung), or Android blur if chosen in the app. */
    private void blurWindow() {
        SharedPreferences p = getSharedPreferences(GridConfig.PREFS, MODE_PRIVATE);
        boolean dim = false;
        boolean stockBlur = GridConfig.load(p).androidBlur;
        if (stockBlur && (Build.VERSION.SDK_INT < 31 || !getWindowManager().isCrossWindowBlurEnabled())) {
            boolean ok = BlurBridge.applyPlainBlur(getWindow().getDecorView());
            getWindow().setBackgroundDrawable(new ColorDrawable(ok ? 0x00000000 : 0xD9101014));
        } else if (stockBlur) {
            if (Build.VERSION.SDK_INT >= 31) {
                getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                android.view.WindowManager.LayoutParams wl = getWindow().getAttributes();
                wl.setBlurBehindRadius(100);
                getWindow().setAttributes(wl);
                getWindow().setBackgroundBlurRadius(100);
                dim = !getWindowManager().isCrossWindowBlurEnabled();
            } else {
                dim = true;
            }
            getWindow().setBackgroundDrawable(new ColorDrawable(dim ? 0xD9101014 : 0x40000000));
        } else {
            getWindow().setBackgroundDrawable(new ColorDrawable(0x00000000));
            if (!BlurBridge.applySamsungBlur(getWindow().getDecorView(), p.getString("blur", ""))) {
                getWindow().setBackgroundDrawable(new ColorDrawable(0xD9101014));
            }
        }
    }

    /** Sizes taken from the quick settings panel on a 1080px wide screen, scaled to this one. */
    private int panelPx(int at1080) {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        return Math.round(at1080 * Math.min(m.widthPixels, m.heightPixels) / 1080f);
    }

    private boolean land() {
        return getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    private int circlePx() { return panelPx(120); }
    private int cellHeightPx() { return circlePx() + dp(8) + dp(44); }

    private GradientDrawable corners(int color, float tl, float tr, float br, float bl) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadii(new float[]{dp(tl), dp(tl), dp(tr), dp(tr), dp(br), dp(br), dp(bl), dp(bl)});
        return g;
    }

    private RippleDrawable ripple(int fill, float radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(radiusDp));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(color(R.color.sec_qs_ripple_background)), bg, mask);
    }

    // ---------------- dialogs ----------------

    private void confirmReset() {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setMessage("Reset your button order?")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Reset", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        cfg.order.clear();
                        cfg.hidden.clear();
                        cfg.save(prefs);
                        getContentResolver().notifyChange(GridConfig.URI, null);
                        load();
                        build();
                    }
                }).show();
    }

    private interface Step { void set(int value); }

    private void showGridDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(12), dp(24), dp(4));
        box.addView(stepper("Columns", cfg.cols, GridConfig.MIN_COLS, GridConfig.MAX_COLS, new Step() {
            @Override public void set(int v) { cfg.cols = v; gridChanged(); }
        }));
        box.addView(stepper("Rows per page", cfg.rows, GridConfig.MIN_ROWS, GridConfig.MAX_ROWS, new Step() {
            @Override public void set(int v) { cfg.rows = v; gridChanged(); }
        }));
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Button grid")
                .setView(box)
                .setPositiveButton("Done", null)
                .show();
    }

    private void gridChanged() {
        cfg.save(prefs);
        getContentResolver().notifyChange(GridConfig.URI, null);
        if (gridPill != null) gridPill.setText(gridLabel());
        activeGrid.refresh(true);
        availGrid.refresh(true);
    }

    private View stepper(String name, int value, final int min, final int max, final Step step) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        row.addView(Ui.text(this, name, 16, Color.WHITE), new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        final int[] v = {value};
        final TextView val = Ui.bold(Ui.text(this, String.valueOf(value), 17, Color.WHITE));
        val.setGravity(Gravity.CENTER);
        TextView minus = roundButton("−");
        TextView plus = roundButton("+");
        minus.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) {
            if (v[0] > min) { v[0]--; val.setText(String.valueOf(v[0])); step.set(v[0]); }
        }});
        plus.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) {
            if (v[0] < max) { v[0]++; val.setText(String.valueOf(v[0])); step.set(v[0]); }
        }});
        row.addView(minus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        row.addView(val, new LinearLayout.LayoutParams(dp(44), dp(40)));
        row.addView(plus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        return row;
    }

    private TextView roundButton(String label) {
        TextView t = Ui.bold(Ui.text(this, label, 20, Color.WHITE));
        t.setGravity(Gravity.CENTER);
        t.setBackground(ripple(0x26FFFFFF, 20));
        t.setClickable(true);
        return t;
    }

    // ---------------- button cells (SecCustomizeTileView) ----------------

    private void makeCell(final Tile t) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setClipChildren(false);
        cell.setClipToPadding(false);

        FrameLayout frame = new FrameLayout(this);
        FrameLayout circle = new FrameLayout(this);
        circle.setBackground(oval(Color.TRANSPARENT));
        frame.addView(circle, new FrameLayout.LayoutParams(circlePx(), circlePx(), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        if (t.icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(t.icon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            circle.addView(iv, new FrameLayout.LayoutParams(circlePx() * 3 / 5, circlePx() * 3 / 5, Gravity.CENTER));
        }
        cell.addView(frame, new LinearLayout.LayoutParams(Ui.MATCH, circlePx() + dp(8)));

        TextView label = Ui.text(this, t.label, 12, 0xBDFAFAFA);
        label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, panelPx(35));
        label.setIncludeFontPadding(false);
        label.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(dp(2), dp(2), dp(2), 0);
        cell.addView(label, new LinearLayout.LayoutParams(Ui.MATCH, dp(43)));

        cell.setContentDescription(t.label);
        cell.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { startDrag(t); return true; }
        });
        t.view = cell;
        t.circle = circle;
        t.labelView = label;
    }

    private GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** Active buttons look like the off tiles of the panel, available ones use the "available" colors. */
    private void styleCell(Tile t, boolean isActive) {
        if (t.view == null) return;
        t.circle.setBackground(oval(isActive ? 0x4DFFFFFF : 0x26FFFFFF));
        t.labelView.setTextColor(0xCCFAFAFF);
    }

    // ---------------- drag and drop (SecQSCustomizerController) ----------------

    private void startDrag(Tile t) {
        if (dragging != null) return;
        final View v = t.view;
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        View.DragShadowBuilder shadow = new View.DragShadowBuilder(v) {
            @Override public void onProvideShadowMetrics(Point size, Point touch) {
                int w = (int) (v.getWidth() * 1.1f), h = (int) (v.getHeight() * 1.1f);
                size.set(w, h);
                touch.set(w / 2, h / 2);
            }
            @Override public void onDrawShadow(Canvas c) {
                c.scale(1.1f, 1.1f);
                v.draw(c);
            }
        };
        dragging = t;
        boolean ok;
        try {
            ok = v.startDragAndDrop(ClipData.newPlainText("button", t.spec), shadow, null, 0);
        } catch (Throwable e) { ok = false; }
        if (ok) {
            v.animate().cancel();
            v.setAlpha(0f);
        } else {
            dragging = null;
        }
    }

    private boolean handleDrag(DragEvent e) {
        switch (e.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                return dragging != null;
            case DragEvent.ACTION_DRAG_LOCATION:
            case DragEvent.ACTION_DRAG_ENTERED:
                if (dragging != null) onDragLocation(e.getX(), e.getY());
                return true;
            case DragEvent.ACTION_DRAG_EXITED:
                cancelFlip();
                return true;
            case DragEvent.ACTION_DROP:
                if (dragging != null) onDragLocation(e.getX(), e.getY());
                return true;
            case DragEvent.ACTION_DRAG_ENDED:
                finishDrag();
                return true;
            default:
                return true;
        }
    }

    private int[] posInRoot(View v) {
        int[] a = new int[2], b = new int[2];
        v.getLocationInWindow(a);
        root.getLocationInWindow(b);
        return new int[]{a[0] - b[0], a[1] - b[1]};
    }

    private boolean inside(View v, float x, float y) {
        int[] p = posInRoot(v);
        return x >= p[0] && x < p[0] + v.getWidth() && y >= p[1] && y < p[1] + v.getHeight();
    }

    private void onDragLocation(float x, float y) {
        lastX = x;
        lastY = y;
        TileGrid grid;
        List<Tile> list;
        if (inside(activeZone, x, y)) { grid = activeGrid; list = active; }
        else if (inside(availZone, x, y)) { grid = availGrid; list = avail; }
        else { cancelFlip(); return; }

        int[] g = posInRoot(grid);
        float gx = x - g[0], gy = y - g[1];
        if (gx < dp(25)) scheduleFlip(grid, -1);
        else if (gx > grid.getWidth() - dp(25)) scheduleFlip(grid, 1);
        else cancelFlip();

        gy = Math.max(0, Math.min(grid.getHeight() - 1, gy));
        gx = Math.max(0, Math.min(grid.getWidth() - 1, gx));
        int idx = grid.indexAt(gx, gy);
        moveDragging(list, idx);
    }

    private void moveDragging(List<Tile> to, int idx) {
        List<Tile> from = active.contains(dragging) ? active : avail;
        int cur = from.indexOf(dragging);
        int max = to.size() - (from == to ? 1 : 0);
        idx = Math.max(0, Math.min(max, idx));
        if (from == to && cur == idx) return;
        from.remove(dragging);
        to.add(Math.min(idx, to.size()), dragging);
        styleCell(dragging, to == active);
        activeGrid.refresh(true);
        availGrid.refresh(true);
    }

    private final Runnable flipRunnable = new Runnable() {
        @Override public void run() {
            if (flipGrid == null || dragging == null) return;
            flipGrid.flip(flipDir);
            onDragLocation(lastX, lastY);
            main.postDelayed(this, 800);
        }
    };

    private void scheduleFlip(TileGrid grid, int dir) {
        if (flipGrid == grid && flipDir == dir) return;
        cancelFlip();
        flipGrid = grid;
        flipDir = dir;
        main.postDelayed(flipRunnable, 450);
    }

    private void cancelFlip() {
        main.removeCallbacks(flipRunnable);
        flipGrid = null;
        flipDir = 0;
    }

    private void finishDrag() {
        cancelFlip();
        if (dragging == null) return;
        Tile t = dragging;
        dragging = null;
        activeGrid.refresh(true);
        availGrid.refresh(true);
        t.view.setAlpha(1f); // after refresh: it cancels running animations, which left the dropped button invisible
        save();
    }

    // ---------------- paged tile grid (CustomizerTileViewPager) ----------------

    private interface PageListener { void onPages(int count, int page); }

    private final class TileGrid extends ViewGroup {
        private final List<Tile> items;
        private final boolean autoRows;
        private int page = 0, pageCount = 1, rows = 3, cols = 4, cellW, rowH;
        private PageListener listener;
        private final int slop;
        private float downX, downY, startScroll;
        private boolean scrolling;
        private VelocityTracker vt;
        private ValueAnimator scrollAnim;

        TileGrid(android.content.Context c, List<Tile> items, boolean autoRows) {
            super(c);
            this.items = items;
            this.autoRows = autoRows;
            this.slop = ViewConfiguration.get(c).getScaledTouchSlop();
            setClipChildren(false);
            setClipToPadding(false);
        }

        void setListener(PageListener l) { listener = l; }

        private void computeMetrics() {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            cols = land() ? 4 : cfg.cols; // each half of a landscape screen fits four
            rows = autoRows || land() ? 2 : cfg.rows;
            cellW = w / cols;
            rowH = Math.min(h / rows, panelPx(288)); // same row pitch as the panel
            int per = cols * rows;
            pageCount = Math.max(1, (items.size() + per - 1) / per);
            if (page > pageCount - 1) page = pageCount - 1;
        }

        int indexAt(float x, float y) {
            if (cellW == 0 || rowH == 0) return 0;
            int c = Math.max(0, Math.min(cols - 1, (int) (x / cellW)));
            int r = Math.max(0, Math.min(rows - 1, (int) (y / rowH)));
            return page * cols * rows + r * cols + c;
        }

        void flip(int dir) { setPage(page + dir, true); }

        void setPage(int p, boolean animate) {
            computeMetrics();
            p = Math.max(0, Math.min(pageCount - 1, p));
            page = p;
            int target = p * getWidth();
            if (scrollAnim != null) scrollAnim.cancel();
            if (animate && getScrollX() != target) {
                scrollAnim = ValueAnimator.ofInt(getScrollX(), target);
                scrollAnim.setDuration(220);
                scrollAnim.setInterpolator(new DecelerateInterpolator());
                scrollAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(ValueAnimator a) { scrollTo((Integer) a.getAnimatedValue(), 0); }
                });
                scrollAnim.start();
            } else {
                scrollTo(target, 0);
            }
            notifyPages();
        }

        private void notifyPages() { if (listener != null) listener.onPages(pageCount, page); }

        /** Re-attaches the cells of this grid and lays them out, optionally sliding them from where they were. */
        void refresh(boolean animate) {
            List<float[]> old = new ArrayList<>();
            for (Tile t : items) {
                View v = t.view;
                if (animate && v.getParent() == this && v.getWidth() > 0) {
                    old.add(new float[]{v.getLeft() + v.getTranslationX(), v.getTop() + v.getTranslationY()});
                } else {
                    old.add(null);
                }
                v.animate().cancel();
                v.setTranslationX(0);
                v.setTranslationY(0);
            }
            Set<View> keep = new HashSet<>();
            for (Tile t : items) keep.add(t.view);
            for (int i = getChildCount() - 1; i >= 0; i--) {
                if (!keep.contains(getChildAt(i))) removeViewAt(i);
            }
            for (Tile t : items) {
                View v = t.view;
                if (v.getParent() != this) {
                    if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
                    addView(v, new ViewGroup.LayoutParams(Ui.WRAP, Ui.WRAP));
                }
            }
            computeMetrics();
            layoutCells();
            if (page > pageCount - 1) setPage(pageCount - 1, false);
            else scrollTo(page * getWidth(), 0);
            notifyPages();
            for (int i = 0; i < items.size(); i++) {
                float[] o = old.get(i);
                if (o == null) continue;
                View v = items.get(i).view;
                float dx = o[0] - v.getLeft(), dy = o[1] - v.getTop();
                if (dx == 0 && dy == 0) continue;
                v.setTranslationX(dx);
                v.setTranslationY(dy);
                v.animate().translationX(0).translationY(0).setDuration(200)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }

        private void layoutCells() {
            if (cellW == 0 || rowH == 0) return;
            int per = cols * rows;
            int labelH = Math.max(dp(18), Math.min(dp(43), rowH - circlePx() - dp(8)));
            for (int i = 0; i < items.size(); i++) {
                Tile t = items.get(i);
                int p = i / per, rem = i % per, r = rem / cols, c = rem % cols;
                int l = p * getWidth() + c * cellW, tp = r * rowH;
                ViewGroup.LayoutParams lp = t.labelView.getLayoutParams();
                if (lp.height != labelH) { lp.height = labelH; t.labelView.setLayoutParams(lp); }
                t.view.measure(MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(rowH, MeasureSpec.EXACTLY));
                t.view.layout(l, tp, l + cellW, tp + rowH);
            }
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            setMeasuredDimension(MeasureSpec.getSize(wSpec), MeasureSpec.getSize(hSpec));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            computeMetrics();
            layoutCells();
            scrollTo(page * getWidth(), 0);
            notifyPages();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (pageCount <= 1) return false;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    startScroll = getScrollX();
                    scrolling = false;
                    if (scrollAnim != null) scrollAnim.cancel();
                    if (vt != null) vt.recycle();
                    vt = VelocityTracker.obtain();
                    vt.addMovement(ev);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (vt != null) vt.addMovement(ev);
                    float dx = ev.getX() - downX, dy = ev.getY() - downY;
                    if (dragging == null && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                        scrolling = true;
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (vt != null) vt.addMovement(ev);
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_MOVE: {
                    float max = (pageCount - 1) * getWidth();
                    float s = startScroll - (ev.getX() - downX);
                    scrollTo((int) Math.max(0, Math.min(max, s)), 0);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    int target = page;
                    if (vt != null) {
                        vt.computeCurrentVelocity(1000);
                        float vx = vt.getXVelocity();
                        float pos = getScrollX() / (float) Math.max(1, getWidth());
                        if (vx < -600) target = (int) Math.ceil(pos - 0.001f);
                        else if (vx > 600) target = (int) Math.floor(pos + 0.001f);
                        else target = Math.round(pos);
                        vt.recycle();
                        vt = null;
                    }
                    scrolling = false;
                    setPage(target, true);
                    return true;
                }
                default:
                    return true;
            }
        }
    }

    // ---------------- page indicator (SecPageIndicator) ----------------

    private final class PageDots extends View {
        private int count = 1, page = 0;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int sel, unsel;

        PageDots(android.content.Context c, int sel, int unsel) {
            super(c);
            this.sel = sel;
            this.unsel = unsel;
        }

        void set(int count, int page) {
            if (this.count == count && this.page == page) return;
            this.count = count;
            this.page = page;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            if (count <= 1) return;
            float r = dp(3), gap = dp(10);
            float total = count * 2 * r + (count - 1) * gap;
            float x = (getWidth() - total) / 2f + r, y = getHeight() / 2f;
            for (int i = 0; i < count; i++) {
                paint.setColor(i == page ? sel : unsel);
                c.drawCircle(x, y, r, paint);
                x += 2 * r + gap;
            }
        }
    }
}
