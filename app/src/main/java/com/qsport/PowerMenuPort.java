package com.qsport;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** One UI 6 power menu look on One UI 9: squircle icons tinted per action, One UI 6 sizes for the side button settings pill. */
final class PowerMenuPort {
    private static final String PKG = "com.android.systemui";
    private static final int SQUIRCLE_INSET_DP = 7; // 70dp icon box, 56dp squircle
    private static final int DEFAULT_COLOR = 0xFF4A4A52;

    /** Resource entry name per view id. Ids never change, so each one is looked up once. */
    private static final Map<Integer, String> idNames = new ConcurrentHashMap<>();
    private static final Map<ImageView, Integer> tints = new WeakHashMap<>();
    private static final Set<ImageView> watched = Collections.newSetFromMap(new WeakHashMap<ImageView, Boolean>());
    private static final Set<View> pills = Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static boolean diagLogged;

    static void install() {
        XposedBridge.hookAllMethods(View.class, "onAttachedToWindow", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                try {
                    View v = (View) p.thisObject;
                    String n = name(v);
                    if (n.equals("sec_global_actions_icon_label_view")) styleItem(v);
                    else if (n.equals("sec_global_actions_key_settings")) styleKey(v);
                } catch (Throwable t) { LegacyPanel.log("power menu: " + t); }
            }
        });
    }

    private static String name(View v) {
        int id = v.getId();
        if (id == View.NO_ID) return "";
        String n = idNames.get(id);
        if (n == null) {
            n = lookup(v, id);
            idNames.put(id, n);
        }
        return n;
    }

    private static String lookup(View v, int id) {
        try {
            Resources r = v.getResources();
            return PKG.equals(r.getResourcePackageName(id)) ? r.getResourceEntryName(id) : "";
        } catch (Throwable t) { return ""; }
    }

    private static int dp(View v, float d) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, d, v.getResources().getDisplayMetrics()));
    }

    private static void setSp(View v, float sp) {
        if (v instanceof TextView) ((TextView) v).setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    }

    /** Restyles the icon and the label texts of one power menu item. */
    private static void styleItem(View v) {
        String n = name(v);
        if (v instanceof ImageView && n.equals("sec_global_actions_icon")) squircle((ImageView) v);
        else if (v instanceof TextView) setSp(v, n.equals("sec_global_actions_label") ? 15 : 13);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) styleItem(g.getChildAt(i));
        }
    }

    /** The side button settings pill: One UI 6 size, corners and dark colour. Done once per pill. */
    private static void styleKey(View f) {
        if (!pills.add(f)) return;
        f.setMinimumWidth(dp(f, 180));
        ViewGroup.LayoutParams lp = f.getLayoutParams();
        if (lp != null && lp.height != dp(f, 36)) {
            lp.height = dp(f, 36);
            f.setLayoutParams(lp);
        }
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0xFF2E2E30);
        pill.setCornerRadius(dp(f, 18));
        f.setBackground(pill);
        if (f instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) f;
            for (int i = 0; i < g.getChildCount(); i++) setSp(g.getChildAt(i), 15);
        }
    }

    /** Original icon drawable per icon (System UI's own, before we swap it for the glyph). */
    private static final java.util.Map<ImageView, Drawable> originals = new java.util.WeakHashMap<>();
    /** White glyph only, without the coloured circle, per icon. */
    private static final java.util.Map<ImageView, Drawable> glyphs = new java.util.WeakHashMap<>();

    /** Squircle behind the icon, in the action colour, with the glyph on top. The coloured circle is removed so it cannot cover the squircle. */
    private static void squircle(final ImageView icon) {
        Integer color = tints.get(icon);
        if (color == null) {
            color = tintOf(icon);
            tints.put(icon, color);
            if (!diagLogged) {
                diagLogged = true;
                Drawable d = icon.getDrawable();
                LegacyPanel.log("power icon drawable: " + (d == null ? "none" : d.getClass().getName()));
            }
        }
        if (!originals.containsKey(icon) && icon.getDrawable() != null) originals.put(icon, icon.getDrawable());
        Drawable glyph = glyphs.get(icon);
        if (glyph == null && originals.get(icon) != null) {
            glyph = glyphOf(icon, originals.get(icon));
            if (glyph != null) glyphs.put(icon, glyph);
        }
        apply(icon, color, glyph);
        if (watched.add(icon)) {
            icon.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    Integer c = tints.get(icon);
                    Drawable g = glyphs.get(icon);
                    if (c != null && (!(icon.getBackground() instanceof InsetDrawable) || (g != null && icon.getDrawable() != g))) apply(icon, c, g);
                    return true;
                }
            });
        }
    }

    private static void apply(ImageView icon, int color, Drawable glyph) {
        Drawable sq = MainHook.moduleDrawable("oneui6_squircle", null);
        if (sq != null) {
            sq = sq.mutate();
            sq.setTint(color);
            icon.setBackground(new InsetDrawable(sq, dp(icon, SQUIRCLE_INSET_DP)));
        }
        if (glyph != null && icon.getDrawable() != glyph) icon.setImageDrawable(glyph);
        icon.setClipToOutline(false); // stop System UI clipping the icon to a circle
    }

    /** Keeps only the white pixels of the icon. Returns null if the icon is not white on a coloured circle, so System UI's own icon stays. */
    private static Drawable glyphOf(ImageView icon, Drawable d) {
        int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(b));
        int opaque = 0, kept = 0;
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int px = b.getPixel(x, y);
                if (Color.alpha(px) < 128) continue;
                opaque++;
                int min = Math.min(Color.red(px), Math.min(Color.green(px), Color.blue(px)));
                if (min >= 200) kept++; else b.setPixel(x, y, 0);
            }
        }
        if (opaque == 0 || kept * 20 < opaque) { b.recycle(); return null; }
        return new android.graphics.drawable.BitmapDrawable(icon.getResources(), b);
    }

    private static int tintOf(ImageView icon) {
        Drawable bg = icon.getBackground();
        if (bg instanceof ColorDrawable) return ((ColorDrawable) bg).getColor();
        Drawable d = icon.getDrawable();
        if (d == null) return DEFAULT_COLOR;
        int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(b));
        int px = b.getPixel(w / 8, h / 2); // inside the left edge: the circle colour if the icon draws one
        b.recycle();
        return Color.alpha(px) < 200 ? DEFAULT_COLOR : (0xFF000000 | px);
    }
}
