package com.qsport;

import android.app.Activity;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Editor for the small tiles card of the quick settings panel (the One UI 6 editor is not available,
 * this is the alternative). Every change is saved immediately and System UI rebuilds the panel live.
 */
public class TileEditorActivity extends Activity {

    private static final class Tile {
        String spec, label;
        Bitmap icon;
    }

    private SharedPreferences prefs;
    private GridConfig cfg;
    private final List<Tile> tiles = new ArrayList<>();
    private LinearLayout root, layoutCard, previewHolder, listHolder;
    private ScrollView scroll;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ContentObserver tilesObserver;

    // drag state
    private int dragFrom = -1, dragTo = -1;
    private float downY;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        if (getActionBar() != null) getActionBar().hide();
        prefs = getSharedPreferences(GridConfig.PREFS, MODE_PRIVATE);
        load();
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        tilesObserver = new ContentObserver(main) {
            @Override public void onChange(boolean selfChange) { load(); build(); }
        };
        try { getContentResolver().registerContentObserver(GridConfig.TILES_URI, false, tilesObserver); } catch (Throwable ignored) { }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (tilesObserver != null) {
            try { getContentResolver().unregisterContentObserver(tilesObserver); } catch (Throwable ignored) { }
            tilesObserver = null;
        }
    }

    // ---------------- data ----------------

    private void load() {
        cfg = GridConfig.load(prefs);
        tiles.clear();
        List<Tile> published = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(GridConfig.KEY_TILES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Tile t = new Tile();
                t.spec = o.getString("spec");
                t.label = o.optString("label", t.spec);
                String icon = o.optString("icon", "");
                if (!icon.isEmpty()) {
                    byte[] raw = Base64.decode(icon, Base64.NO_WRAP);
                    t.icon = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                }
                published.add(t);
            }
        } catch (Throwable ignored) { }
        tiles.addAll(cfg.arrange(published, new GridConfig.Key<Tile>() { @Override public String spec(Tile t) { return t.spec; } }, false));
    }

    /** Saves right away; System UI is told through the content provider and rebuilds the panel. */
    private void save() {
        cfg.order.clear();
        for (Tile t : tiles) cfg.order.add(t.spec);
        cfg.save(prefs);
        getContentResolver().notifyChange(GridConfig.URI, null);
    }

    // ---------------- ui ----------------

    private void build() {
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(26), dp(22), dp(32));
        scroll.addView(root);

        TextView back = Ui.bold(Ui.text(this, "‹  Back", 15, Ui.ACCENT));
        back.setPadding(0, dp(4), dp(16), dp(10));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        root.addView(back);

        TextView title = Ui.bold(Ui.text(this, "Tile editor", 30, Ui.WHITE));
        root.addView(title);
        TextView sub = Ui.text(this, "Customize the small tiles card of the quick settings panel. "
                + "Changes are saved instantly and shown live on the panel.", 14, Ui.MUTED);
        sub.setLineSpacing(dp(3), 1f);
        sub.setPadding(0, dp(8), 0, dp(20));
        root.addView(sub);

        if (tiles.isEmpty()) {
            LinearLayout empty = Ui.card(this, Ui.CARD, 20, 20);
            TextView h = Ui.bold(Ui.text(this, "No tiles yet", 17, Ui.WHITE));
            TextView body = Ui.text(this, "QSPort6 reads your tiles from System UI. Enable the module in LSPosed, restart "
                    + "System UI and pull down the quick settings panel once. This screen fills in by itself.", 13, Ui.MUTED);
            body.setPadding(0, dp(8), 0, 0);
            body.setLineSpacing(dp(3), 1f);
            empty.addView(h);
            empty.addView(body);
            root.addView(empty);
            setContentView(scroll);
            return;
        }

        // layout card (columns / rows)
        layoutCard = Ui.card(this, Ui.CARD, 20, 18);
        layoutCard.addView(Ui.label(this, "GRID SIZE"));
        layoutCard.addView(stepper("Columns", cfg.cols, GridConfig.MIN_COLS, GridConfig.MAX_COLS, new Step() {
            @Override public void set(int v) { cfg.cols = v; changed(); }
        }));
        layoutCard.addView(stepper("Rows per page", cfg.rows, GridConfig.MIN_ROWS, GridConfig.MAX_ROWS, new Step() {
            @Override public void set(int v) { cfg.rows = v; changed(); }
        }));
        root.addView(layoutCard, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 14));

        // preview
        root.addView(Ui.label(this, "PREVIEW"), Ui.lp(this, Ui.WRAP, Ui.WRAP, 6, 10));
        previewHolder = new LinearLayout(this);
        previewHolder.setOrientation(LinearLayout.VERTICAL);
        root.addView(previewHolder);
        buildPreview();

        // list
        root.addView(Ui.label(this, "TILES"), Ui.lp(this, Ui.WRAP, Ui.WRAP, 18, 4));
        TextView hint = Ui.text(this, "Drag ≡ to reorder. Use the switch to show or hide a tile.", 12, Ui.MUTED);
        hint.setPadding(0, 0, 0, dp(10));
        root.addView(hint);
        listHolder = new LinearLayout(this);
        listHolder.setOrientation(LinearLayout.VERTICAL);
        listHolder.setClipChildren(false);
        root.addView(listHolder);
        buildList();

        TextView reset = Ui.button(this, "Reset to default", Ui.CARD_2, Ui.WHITE);
        reset.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            cfg = new GridConfig();
            cfg.save(prefs);
            getContentResolver().notifyChange(GridConfig.URI, null);
            load();
            build();
        }});
        root.addView(reset, Ui.lp(this, Ui.MATCH, Ui.WRAP, 18, 0));

        setContentView(scroll);
    }

    private void changed() {
        save();
        buildPreview();
    }

    private interface Step { void set(int value); }

    private View stepper(String name, int value, final int min, final int max, final Step step) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, 0);
        TextView n = Ui.text(this, name, 15, Ui.WHITE);
        row.addView(n, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        final int[] v = {value};
        final TextView val = Ui.bold(Ui.text(this, String.valueOf(value), 17, Ui.WHITE));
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
        TextView t = Ui.bold(Ui.text(this, label, 20, Ui.WHITE));
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.ripple(this, Ui.CARD_2, 20));
        t.setClickable(true);
        return t;
    }

    // ---------------- preview ----------------

    private void buildPreview() {
        previewHolder.removeAllViews();
        List<Tile> visible = new ArrayList<>();
        for (Tile t : tiles) if (!cfg.hidden.contains(t.spec)) visible.add(t);
        int perPage = cfg.cols * cfg.rows;
        int pages = Math.max(1, (visible.size() + perPage - 1) / perPage);
        if (visible.isEmpty()) {
            previewHolder.addView(Ui.text(this, "All tiles are hidden.", 13, Ui.MUTED));
            return;
        }
        for (int p = 0; p < pages; p++) {
            LinearLayout card = Ui.card(this, Ui.CARD, 20, 10);
            TextView page = Ui.text(this, "Page " + (p + 1), 11, Ui.MUTED);
            page.setPadding(dp(6), 0, 0, dp(6));
            card.addView(page);
            for (int r = 0; r < cfg.rows; r++) {
                LinearLayout row = new LinearLayout(this);
                for (int c = 0; c < cfg.cols; c++) {
                    int idx = p * perPage + r * cfg.cols + c;
                    row.addView(idx < visible.size() ? previewCell(visible.get(idx)) : emptyCell(),
                            new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
                }
                card.addView(row);
            }
            previewHolder.addView(card, Ui.lp(this, Ui.MATCH, Ui.WRAP, 0, 10));
        }
    }

    private View previewCell(Tile t) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(2), dp(6), dp(2), dp(6));
        cell.addView(iconCircle(t, 38, 22));
        TextView l = Ui.text(this, t.label, 10, Ui.WHITE);
        l.setGravity(Gravity.CENTER);
        l.setMaxLines(2);
        l.setEllipsize(TextUtils.TruncateAt.END);
        l.setPadding(0, dp(4), 0, 0);
        cell.addView(l, new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
        return cell;
    }

    private View emptyCell() {
        View v = new View(this);
        v.setMinimumHeight(dp(66));
        return v;
    }

    private View iconCircle(Tile t, int sizeDp, int iconDp) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Ui.CARD_2);
        f.setBackground(g);
        if (t.icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(t.icon);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER);
            f.addView(iv, lp);
        }
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return f;
    }

    // ---------------- list with drag to reorder ----------------

    private void buildList() {
        listHolder.removeAllViews();
        for (int i = 0; i < tiles.size(); i++) {
            final Tile t = tiles.get(i);
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(6), 0, dp(14), 0);
            row.setBackground(Ui.shape(this, Ui.CARD, 18));
            row.setTag(i);

            TextView handle = Ui.bold(Ui.text(this, "≡", 24, Ui.MUTED));
            handle.setGravity(Gravity.CENTER);
            handle.setOnTouchListener(dragListener(row));
            row.addView(handle, new LinearLayout.LayoutParams(dp(46), Ui.MATCH));

            row.addView(iconCircle(t, 40, 24));

            TextView label = Ui.text(this, t.label, 15, Ui.WHITE);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setPadding(dp(14), 0, dp(8), 0);
            row.addView(label, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));

            Switch sw = new Switch(this);
            sw.setChecked(!cfg.hidden.contains(t.spec));
            sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                    if (on) cfg.hidden.remove(t.spec); else cfg.hidden.add(t.spec);
                    changed();
                }
            });
            row.addView(sw);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.MATCH, dp(64));
            lp.bottomMargin = dp(8);
            listHolder.addView(row, lp);
        }
    }

    private View.OnTouchListener dragListener(final View row) {
        return new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent ev) {
                int n = listHolder.getChildCount();
                float pitch = dp(72);
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dragFrom = (Integer) row.getTag();
                        dragTo = dragFrom;
                        downY = ev.getRawY();
                        row.setElevation(dp(10));
                        scroll.requestDisallowInterceptTouchEvent(true);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        if (dragFrom < 0) return true;
                        float dy = ev.getRawY() - downY;
                        dy = Math.max(-dragFrom * pitch, Math.min((n - 1 - dragFrom) * pitch, dy));
                        row.setTranslationY(dy);
                        dragTo = GridConfig.clamp(dragFrom + Math.round(dy / pitch), 0, n - 1);
                        for (int i = 0; i < n; i++) {
                            if (i == dragFrom) continue;
                            float shift = 0;
                            if (dragFrom < dragTo && i > dragFrom && i <= dragTo) shift = -pitch;
                            else if (dragFrom > dragTo && i >= dragTo && i < dragFrom) shift = pitch;
                            listHolder.getChildAt(i).setTranslationY(shift);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragFrom >= 0) {
                            int from = dragFrom, to = dragTo;
                            dragFrom = -1;
                            if (a(ev) && from != to) {
                                Tile moved = tiles.remove(from);
                                tiles.add(to, moved);
                                changed();
                            }
                            buildList();
                        }
                        return true;
                    default:
                        return true;
                }
            }
            private boolean a(MotionEvent ev) { return ev.getActionMasked() == MotionEvent.ACTION_UP; }
        };
    }
}
