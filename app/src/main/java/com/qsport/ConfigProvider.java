package com.qsport;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * Bridge between this app and System UI (different processes):
 * "get" returns the tile card configuration, "publishTiles" (System UI only) stores the list of current tiles
 * so the editor can show them. Changes are announced with notifyChange so System UI updates live.
 */
public class ConfigProvider extends ContentProvider {

    @Override public boolean onCreate() { return true; }

    private SharedPreferences prefs() {
        return getContext().getSharedPreferences(GridConfig.PREFS, android.content.Context.MODE_PRIVATE);
    }

    /** Only this app and System UI may read or write the configuration. */
    private boolean trusted() {
        String p = getCallingPackage();
        return p != null && (p.equals(getContext().getPackageName()) || p.equals("com.android.systemui"));
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        Bundle out = new Bundle();
        if (!trusted()) return out;
        if ("get".equals(method)) {
            out.putString("json", prefs().getString(GridConfig.KEY_CONFIG, ""));
            return out;
        }
        if ("publishTiles".equals(method) && extras != null) {
            if (!"com.android.systemui".equals(getCallingPackage())) return out;
            String tiles = extras.getString("tiles", "");
            SharedPreferences p = prefs();
            if (!tiles.equals(p.getString(GridConfig.KEY_TILES, ""))) {
                p.edit().putString(GridConfig.KEY_TILES, tiles).putLong(GridConfig.KEY_TILES_AT, System.currentTimeMillis()).apply();
                getContext().getContentResolver().notifyChange(GridConfig.TILES_URI, null);
            } else {
                p.edit().putLong(GridConfig.KEY_TILES_AT, System.currentTimeMillis()).apply();
            }
            return out;
        }
        if ("publishBlur".equals(method) && extras != null) {
            if ("com.android.systemui".equals(getCallingPackage())) {
                prefs().edit().putString("blur", extras.getString("blur", "")).apply();
            }
            return out;
        }
        return super.call(method, arg, extras);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
