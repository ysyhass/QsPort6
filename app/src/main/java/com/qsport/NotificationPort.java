package com.qsport;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Restyles parts of the One UI 9 notification shade after One UI 6. Behavior stays System UI own. */
final class NotificationPort {
    private static final String BASE = "com.android.systemui.statusbar.notification.";
    private static final String PKG = "com.android.systemui";
    private static final String ROW_TAG = "qsport_footer_row";

    static void install(ClassLoader cl) {
        XC_MethodHook footer = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                final View v = (View) p.thisObject;
                if (!hookLogged) { hookLogged = true; LegacyPanel.log("footer hook fired"); }
                v.post(new Runnable() { @Override public void run() { styleFooter(v); } });
            }
        };
        XC_MethodHook header = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) { styleHeader(p.thisObject); }
        };
        try {
            Class<?> f = cl.loadClass(BASE + "footer.ui.view.FooterView");
            int n = 0;
            for (String m : new String[]{"onFinishInflate", "updateColors", "updateColors$1", "onConfigurationChanged"}) {
                n += XposedBridge.hookAllMethods(f, m, footer).size();
            }
            LegacyPanel.log("footer hooks attached: " + n);
        } catch (Throwable t) { LegacyPanel.log("footer hook: " + t); }
        for (String w : new String[]{"NotificationHeaderViewWrapper", "NotificationTemplateViewWrapper"}) {
            try {
                XposedBridge.hookAllMethods(cl.loadClass(BASE + "row.wrapper." + w), "onContentUpdated", header);
            } catch (Throwable t) { LegacyPanel.log("header hook: " + t); }
        }
    }

    private static long sweptAt, missLoggedAt;
    private static boolean rowLogged, footerLogged, hookLogged;
    private static View rowParent;
    private static final android.view.ViewOutlineProvider CIRCLE = new android.view.ViewOutlineProvider() {
        @Override public void getOutline(View v, android.graphics.Outline o) {
            int d = Math.min(v.getWidth(), v.getHeight());
            int left = (v.getWidth() - d) / 2, top = (v.getHeight() - d) / 2;
            o.setOval(left, top, left + d, top + d);
        }
    };

    /** Walks the shade a few times a second and styles whatever notification views are really there. */
    static void sweep(View shade) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - sweptAt < 250 || !shade.isShown()) return;
        sweptAt = now;
        try { walk(shade); } catch (Throwable t) { LegacyPanel.log("sweep: " + t); }
    }

    private static void walk(View v) {
        String cls = v.getClass().getName();
        // the shelf (notification settings and clear) and the footer are styled even while hidden
        if (cls.endsWith("NotificationShelf")) { styleShelf(v); return; }
        if (cls.endsWith("FooterView")) {
            if (!footerLogged) {
                footerLogged = true;
                LegacyPanel.log("footer found vis=" + v.getVisibility() + " " + v.getWidth() + "x" + v.getHeight());
                dump(v, 0, new int[]{30}, true);
            }
            styleFooter(v);
            return;
        }
        if (v.getVisibility() != View.VISIBLE) return;
        if (cls.endsWith("ExpandableNotificationRow")) {
            if (!rowLogged && v.getHeight() > 0) {
                rowLogged = true;
                dump(v, 0, new int[]{90}, false);
                if (v.getParent() instanceof View) rowParent = (View) v.getParent();
            }
            styleRow(v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i));
        }
    }

    private static String idName(View v) {
        if (v.getId() == View.NO_ID) return "-";
        try { return v.getResources().getResourceEntryName(v.getId()); } catch (Throwable t) { return "?"; }
    }

    /** Notification icons become circles; card text gets the One UI 6 sizes. */
    private static void styleRow(View v) {
        String id = idName(v);
        if (id.equals("icon") || id.equals("app_icon") || id.equals("conversation_icon")) {
            if (v.getOutlineProvider() != CIRCLE) {
                v.setOutlineProvider(CIRCLE);
                v.setClipToOutline(true);
            }
        } else if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (id.equals("app_name_text") || id.equals("time")) text(t, 12, 400);
            else if (id.equals("title")) text(t, 14, 700);
            else if (id.equals("text") || id.equals("big_text")) text(t, 14, 400);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) styleRow(g.getChildAt(i));
        }
    }

    private static void text(TextView t, float sp, int weight) {
        float px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, t.getResources().getDisplayMetrics());
        if (Math.abs(t.getTextSize() - px) < 0.5f) return;
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        t.setTypeface(face(weight));
    }

    /** Logs the real view tree once, so the styling can be matched to this phone. */
    private static void dump(View v, int depth, int[] left, boolean hidden) {
        if (left[0]-- <= 0 || (!hidden && v.getVisibility() != View.VISIBLE)) return;
        LegacyPanel.log("tree " + depth + " " + v.getClass().getSimpleName() + " id=" + idName(v)
                + " vis=" + v.getVisibility() + " " + v.getWidth() + "x" + v.getHeight());
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) dump(g.getChildAt(i), depth + 1, left, hidden);
        }
    }

    private static Object field(Object o, String name) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException ignored) { }
        }
        throw new NoSuchFieldException(name);
    }

    private static int dp(View v, float d) { return Math.round(d * v.getResources().getDisplayMetrics().density); }

    private static Typeface face(int weight) {
        return Typeface.create(Typeface.create("sec", Typeface.NORMAL), weight, false);
    }

    private static boolean shelfLogged;

    private static View byId(View root, String name) {
        int rid = root.getResources().getIdentifier(name, "id", PKG);
        return rid == 0 ? null : root.findViewById(rid);
    }

    /** One UI 6 shelf: gear and Notification settings on the left, a small outlined Clear pill on the right. */
    private static void styleShelf(View shelf) {
        try {
            View sv = byId(shelf, "noti_setting"), cv = byId(shelf, "clear_all");
            if (!(sv instanceof TextView) || !(cv instanceof TextView)) {
                if (!shelfLogged) { shelfLogged = true; LegacyPanel.log("shelf buttons missing: " + sv + " " + cv); }
                return;
            }
            if (!shelfLogged) { shelfLogged = true; LegacyPanel.log("shelf found " + shelf.getWidth() + "x" + shelf.getHeight()); }
            TextView settings = (TextView) sv, clear = (TextView) cv;
            Resources r = shelf.getResources();
            shelfText(settings, 0xFFFCFCFF);
            shelfText(clear, 0xCCFCFCFF);
            shelfHeight(settings, shelf);
            shelfHeight(clear, shelf);
            if (!"qsport".equals(settings.getTag())) {
                settings.setTag("qsport");
                settings.setBackground(shelfButton(shelf, Color.TRANSPARENT, 0));
            }
            int gid = r.getIdentifier("notification_setting_icon", "drawable", PKG);
            Drawable[] cd = settings.getCompoundDrawablesRelative();
            if (gid != 0 && (cd[0] == null || cd[0].getBounds().width() != dp(shelf, 14))) {
                Drawable gear = shelf.getContext().getDrawable(gid).mutate();
                gear.setBounds(0, 0, dp(shelf, 14), dp(shelf, 14));
                gear.setTint(0xFFFCFCFF);
                settings.setCompoundDrawablesRelative(gear, null, null, null);
                settings.setCompoundDrawablePadding(dp(shelf, 5));
            }
            settings.setPadding(dp(shelf, 5), 0, dp(shelf, 6), 0);
            if (!"qsport".equals(clear.getTag())) {
                clear.setTag("qsport");
                clear.setBackground(shelfButton(shelf, 0x24000000, 0x05FFFFFF));
            }
            clear.setPadding(dp(shelf, 12), 0, dp(shelf, 12), 0);
        } catch (Throwable t) { LegacyPanel.log("shelf: " + t); }
    }

    private static void shelfText(TextView t, int color) {
        float px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12, t.getResources().getDisplayMetrics());
        if (Math.abs(t.getTextSize() - px) > 0.5f) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        if (t.getCurrentTextColor() != color) t.setTextColor(color);
    }

    private static void shelfHeight(View v, View shelf) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (!(lp instanceof LinearLayout.LayoutParams)) return;
        LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) lp;
        int h = dp(shelf, 24);
        if (l.height == h && l.gravity == Gravity.CENTER_VERTICAL) return;
        l.height = h;
        l.gravity = Gravity.CENTER_VERTICAL;
        v.setLayoutParams(l);
    }

    private static Drawable shelfButton(View shelf, int fill, int stroke) {
        GradientDrawable body = new GradientDrawable();
        body.setColor(fill);
        body.setCornerRadius(dp(shelf, 12));
        if (stroke != 0) body.setStroke(dp(shelf, 1), stroke);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(shelf, 12));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), body, mask);
    }

    /** The button: the field System UI keeps it in, or the view with that id. */
    private static View button(View footer, String field, String id) {
        try {
            Object o = field(footer, field);
            if (o instanceof View) return (View) o;
        } catch (Throwable ignored) { }
        int rid = footer.getResources().getIdentifier(id, "id", PKG);
        return rid == 0 ? null : footer.findViewById(rid);
    }

    /**
     * One UI 9 lays the footer out with a ConstraintLayout (history, clear all, settings). The two buttons we keep are
     * moved into a plain row, settings on the left and clear on the right, so the layout no longer depends on it.
     */
    private static LinearLayout footerRow(View footer, View settings, View clear) {
        ViewGroup cur = (ViewGroup) settings.getParent();
        if (cur != null && ROW_TAG.equals(cur.getTag())) return (LinearLayout) cur;
        if (cur == null) return null;
        LinearLayout row = new LinearLayout(footer.getContext());
        row.setTag(ROW_TAG);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(footer, 16), 0, dp(footer, 16), 0);
        ViewGroup host = cur instanceof FrameLayout ? cur : (ViewGroup) cur.getParent();
        if (host == null) return null;
        int index = host == cur ? host.getChildCount() : host.indexOfChild(cur) + 1;
        cur.removeView(settings);
        if (clear.getParent() instanceof ViewGroup) ((ViewGroup) clear.getParent()).removeView(clear);
        row.addView(settings, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(footer, 32)));
        row.addView(new View(footer.getContext()), new LinearLayout.LayoutParams(0, 1, 1f));
        row.addView(clear, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(footer, 32)));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(footer, 48));
        host.addView(row, index, lp);
        if (host != cur) cur.setVisibility(View.GONE); // only the hidden history button is left of the old layout
        LegacyPanel.log("footer row built in " + host.getClass().getSimpleName());
        return row;
    }

    /** "Notification settings" with a gear on the left, a small "Clear" pill on the right. */
    private static void styleFooter(View footer) {
        try {
            View sv = button(footer, "mSettingsButton", "settings_button");
            View cv = button(footer, "mClearAllButton", "dismiss_text");
            View history = button(footer, "mHistoryButton", "history_button");
            if (history != null && history.getVisibility() != View.GONE) history.setVisibility(View.GONE);
            if (!(sv instanceof TextView) || !(cv instanceof TextView)) {
                LegacyPanel.log("footer buttons missing: settings=" + sv + " clear=" + cv);
                return;
            }
            TextView settings = (TextView) sv, clear = (TextView) cv;
            footerRow(footer, settings, clear);
            Resources r = footer.getResources();

            flat(settings);
            if (settings.getBackground() != null) settings.setBackground(null);
            setText(settings, string(r, "notification_settings_button_description", "Notification settings"));
            int id = r.getIdentifier("tw_ic_ab_setting_mtrl", "drawable", PKG);
            if (id != 0) {
                Drawable[] now = settings.getCompoundDrawablesRelative();
                if (now[0] == null || now[0].getBounds().width() != dp(footer, 16)) {
                    Drawable gear = footer.getContext().getDrawable(id).mutate();
                    gear.setBounds(0, 0, dp(footer, 16), dp(footer, 16));
                    settings.setCompoundDrawablesRelative(gear, null, null, null);
                    settings.setCompoundDrawablePadding(dp(footer, 6));
                }
                settings.setCompoundDrawableTintList(ColorStateList.valueOf(0xE6FFFFFF));
            }
            settings.setPadding(0, 0, dp(footer, 8), 0);

            flat(clear);
            if (!(clear.getBackground() instanceof GradientDrawable)) {
                GradientDrawable pill = new GradientDrawable();
                pill.setColor(0x33FFFFFF);
                pill.setCornerRadius(dp(footer, 16));
                clear.setBackground(pill);
            }
            setText(clear, "Clear");
            clear.setPadding(dp(footer, 18), 0, dp(footer, 18), 0);
        } catch (Throwable t) { LegacyPanel.log("footer: " + t); }
    }

    private static String string(Resources r, String name, String fallback) {
        int id = r.getIdentifier(name, "string", PKG);
        return id == 0 ? fallback : r.getString(id);
    }

    private static void setText(TextView t, CharSequence s) {
        if (!s.toString().contentEquals(t.getText())) t.setText(s);
    }

    private static void flat(TextView t) {
        float px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13, t.getResources().getDisplayMetrics());
        if (Math.abs(t.getTextSize() - px) > 0.5f) {
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
            t.setTypeface(face(400));
        }
        if (t.getCurrentTextColor() != 0xE6FFFFFF) t.setTextColor(0xE6FFFFFF);
        if (t.isAllCaps()) t.setAllCaps(false);
        t.setMinWidth(0);
        t.setMinimumWidth(0);
        t.setMinHeight(0);
        t.setMinimumHeight(0);
        t.setGravity(Gravity.CENTER);
    }

    /** One UI 6 card text: small app name and time, bold 14sp title, 14sp body. Colors stay System UI. */
    private static void styleHeader(Object wrapper) {
        try {
            View card = (View) field(wrapper, "mView");
            size(card, "app_name_text", 12, 400);
            size(card, "time", 12, 400);
            size(card, "title", 14, 700);
            size(card, "text", 14, 400);
            size(card, "big_text", 14, 400);
        } catch (Throwable t) { LegacyPanel.log("card: " + t); }
    }

    private static void size(View card, String name, float sp, int weight) {
        View v = card.findViewById(card.getResources().getIdentifier(name, "id", "com.android.systemui"));
        if (!(v instanceof TextView)) return;
        ((TextView) v).setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        ((TextView) v).setTypeface(face(weight));
    }
}
