package com.qsport;

import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * User configuration of the small tiles card (order, hidden tiles, columns, rows).
 * Stored by the module app, read by System UI through {@link ConfigProvider}.
 */
final class GridConfig {
    static final String AUTHORITY = "com.qsport.oneui6qs.config";
    static final Uri URI = Uri.parse("content://" + AUTHORITY + "/config");
    static final Uri TILES_URI = Uri.parse("content://" + AUTHORITY + "/tiles");
    static final String PREFS = "qsport_config";
    static final String KEY_CONFIG = "config";
    static final String KEY_TILES = "tiles";
    static final String KEY_TILES_AT = "tiles_at";

    static final int DEF_COLS = 4, DEF_ROWS = 3, MIN_COLS = 3, MAX_COLS = 5, MIN_ROWS = 2, MAX_ROWS = 4;

    final List<String> order = new ArrayList<>();
    final Set<String> hidden = new LinkedHashSet<>();
    int cols = DEF_COLS;
    int rows = DEF_ROWS;
    boolean androidBlur;
    boolean quickLongPressMenu; // off: long press on a collapsed quick tile does nothing (the old bug is opt-in)

    interface Key<T> { String spec(T item); }

    static GridConfig fromJson(String json) {
        GridConfig c = new GridConfig();
        if (json == null || json.isEmpty()) return c;
        try {
            JSONObject o = new JSONObject(json);
            JSONArray order = o.optJSONArray("order");
            if (order != null) for (int i = 0; i < order.length(); i++) c.order.add(order.getString(i));
            JSONArray hidden = o.optJSONArray("hidden");
            if (hidden != null) for (int i = 0; i < hidden.length(); i++) c.hidden.add(hidden.getString(i));
            c.cols = clamp(o.optInt("cols", DEF_COLS), MIN_COLS, MAX_COLS);
            c.androidBlur = o.optBoolean("androidBlur");
            c.quickLongPressMenu = o.optBoolean("quickLongPressMenu");
            c.rows = clamp(o.optInt("rows", DEF_ROWS), MIN_ROWS, MAX_ROWS);
        } catch (Throwable ignored) { }
        return c;
    }

    String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("order", new JSONArray(order));
            o.put("hidden", new JSONArray(hidden));
            o.put("cols", cols);
            o.put("rows", rows);
            o.put("androidBlur", androidBlur);
            o.put("quickLongPressMenu", quickLongPressMenu);
            return o.toString();
        } catch (Throwable t) { return "{}"; }
    }

    static GridConfig load(SharedPreferences p) { return fromJson(p.getString(KEY_CONFIG, "")); }

    void save(SharedPreferences p) { p.edit().putString(KEY_CONFIG, toJson()).apply(); }

    /** Configured order first, unknown items (e.g. newly added tiles) after, optionally without the hidden ones. */
    <T> List<T> arrange(List<T> items, Key<T> key, boolean dropHidden) {
        Map<String, T> bySpec = new LinkedHashMap<>();
        for (T t : items) bySpec.put(key.spec(t), t);
        List<T> out = new ArrayList<>();
        for (String s : order) {
            T t = bySpec.remove(s);
            if (t != null) out.add(t);
        }
        out.addAll(bySpec.values());
        if (dropHidden) {
            List<T> kept = new ArrayList<>();
            for (T t : out) if (!hidden.contains(key.spec(t))) kept.add(t);
            return kept;
        }
        return out;
    }

    static int clamp(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }
}
