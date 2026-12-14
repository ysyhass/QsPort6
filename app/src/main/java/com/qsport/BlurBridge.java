package com.qsport;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;

import org.json.JSONArray;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Records how System UI builds its own panel blur, so the tile editor can replay exactly the same one,
 * and swaps that blur for Android blur when the user turns the switch on.
 */
final class BlurBridge {
    private static final Map<Object, List<Object[]>> calls = Collections.synchronizedMap(new WeakHashMap<Object, List<Object[]>>());
    private static final Set<Object> panelBuilders = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    private static final Map<Object, List<Object[]>> panelInfos = Collections.synchronizedMap(new WeakHashMap<Object, List<Object[]>>());
    private static final Map<View, Drawable> replaced = new WeakHashMap<>();
    private static Object windowBuilder;
    private static boolean android_;
    private static long readAt, sentAt;
    private static int bestRadius;

    static void install(ClassLoader cl) {
        try {
            Class<?> builder = Class.forName("android.view.SemBlurInfo$Builder");
            Set<String> names = new HashSet<>();
            for (Method m : builder.getDeclaredMethods()) if (m.getName().startsWith("set")) names.add(m.getName());
            for (final String name : names) {
                XposedBridge.hookAllMethods(builder, name, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam p) {
                        List<Object[]> l = calls.get(p.thisObject);
                        if (l == null) calls.put(p.thisObject, l = new ArrayList<>());
                        l.add(new Object[]{name, p.args.clone()});
                    }
                });
            }
            hookSource(cl, "com.android.systemui.blur.domain.interactor.SecPanelWindowBlurInteractor", true);
            hookSource(cl, "com.android.systemui.blur.SecQSNewBlurView", false);
            XposedBridge.hookAllMethods(builder, "build", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    List<Object[]> l = calls.get(p.thisObject);
                    if (l != null && panelBuilders.contains(p.thisObject) && p.getResult() != null) {
                        panelInfos.put(p.getResult(), new ArrayList<>(l));
                    }
                }
            });
            XposedBridge.hookAllMethods(View.class, "semSetBlurInfo", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) { apply((View) p.thisObject, p); }
            });
        } catch (Throwable t) { LegacyPanel.log("blur hook failed: " + t); }
    }

    private static void hookSource(ClassLoader cl, String cls, final boolean window) {
        try {
            XposedBridge.hookAllMethods(cl.loadClass(cls), "getSemBlurInfoBuilder", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Object b = p.getResult();
                    if (b == null) return;
                    panelBuilders.add(b);
                    if (window) windowBuilder = b;
                }
            });
        } catch (Throwable t) { LegacyPanel.log("blur source " + cls + ": " + t); }
    }

    private static int radiusOf(List<Object[]> l) {
        int r = 0;
        for (Object[] c : l) if ("setRadius".equals(c[0])) r = (Integer) ((Object[]) c[1])[0];
        return r;
    }

    private static void apply(View v, XC_MethodHook.MethodHookParam p) {
        try {
            Object info = p.args[0];
            List<Object[]> l = info == null ? null : panelInfos.get(info);
            if (l != null) publish(v.getContext(), l);
            if (!useAndroidBlur(v.getContext()) || l == null) {
                if (replaced.containsKey(v)) v.setBackground(replaced.remove(v));
                return;
            }
            android.view.WindowManager wm = (android.view.WindowManager) v.getContext().getSystemService(Context.WINDOW_SERVICE);
            if (android.os.Build.VERSION.SDK_INT < 31 || !wm.isCrossWindowBlurEnabled()) {
                p.args[0] = plainBlur(radiusOf(l));
                return;
            }
            Object root = View.class.getMethod("getViewRootImpl").invoke(v);
            if (root == null) return;
            Drawable blur = (Drawable) root.getClass().getMethod("createBackgroundBlurDrawable").invoke(root);
            blur.getClass().getMethod("setBlurRadius", int.class).invoke(blur, Math.min(150, radiusOf(l)));
            blur.getClass().getMethod("setColor", int.class).invoke(blur, 0x40000000);
            for (Object[] c : l) {
                Object[] a = (Object[]) c[1];
                if ("setBackgroundCornerRadius".equals(c[0]) && a.length == 1) {
                    blur.getClass().getMethod("setCornerRadius", float.class).invoke(blur, a[0]);
                }
            }
            if (!replaced.containsKey(v)) replaced.put(v, v.getBackground());
            v.setBackground(blur);
            p.args[0] = null;
        } catch (Throwable t) { LegacyPanel.log("android blur: " + t); }
    }

    private static boolean useAndroidBlur(Context c) {
        long now = System.currentTimeMillis();
        if (now - readAt > 2000) {
            readAt = now;
            try {
                Bundle b = c.getContentResolver().call(GridConfig.URI, "get", null, null);
                if (b != null) android_ = GridConfig.fromJson(b.getString("json", "")).androidBlur;
            } catch (Throwable ignored) { }
        }
        return android_;
    }

    /** Sends the strongest version of the window blur to the app, at most every few seconds. */
    private static void publish(final Context c, List<Object[]> l) {
        if (windowBuilder == null) return;
        int r = radiusOf(l);
        long now = System.currentTimeMillis();
        if (r <= 0 || r < bestRadius || (r == bestRadius && now - sentAt < 10000)) return;
        bestRadius = r;
        sentAt = now;
        try {
            JSONArray out = new JSONArray();
            for (Object[] call : l) {
                JSONArray one = new JSONArray().put(call[0]);
                boolean ok = true;
                for (Object a : (Object[]) call[1]) {
                    if (a instanceof Integer) one.put("i" + a);
                    else if (a instanceof Float) one.put("f" + a);
                    else ok = false;
                }
                if (ok) out.put(one);
            }
            final Bundle extras = new Bundle();
            extras.putString("blur", out.toString());
            new Thread(new Runnable() { @Override public void run() {
                try { c.getContentResolver().call(GridConfig.URI, "publishBlur", null, extras); } catch (Throwable ignored) { }
            }}).start();
        } catch (Throwable ignored) { }
    }

    private static Object plainBlur(int radius) throws Exception {
        Class<?> builder = Class.forName("android.view.SemBlurInfo$Builder");
        Object b = builder.getConstructor(int.class).newInstance(0);
        builder.getMethod("setRadius", int.class).invoke(b, Math.min(150, radius));
        builder.getMethod("setBackgroundColor", int.class).invoke(b, radius > 0 ? 0x40000000 : 0);
        return builder.getMethod("build").invoke(b);
    }

    static boolean applyPlainBlur(View target) {
        try {
            View.class.getMethod("semSetBlurInfo", Class.forName("android.view.SemBlurInfo")).invoke(target, plainBlur(120));
            return true;
        } catch (Throwable t) { return false; }
    }

    /** A light extra settle on the volume panel content; System UI keeps driving the panel itself. */
    static void installVolumeMotion() {
        XposedBridge.hookAllMethods(View.class, "onAttachedToWindow", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (!p.thisObject.getClass().getName().endsWith("volume.view.standard.VolumePanelView")) return;
                final android.view.ViewGroup panel = (android.view.ViewGroup) p.thisObject;
                panel.post(new Runnable() { @Override public void run() {
                    if (panel.getChildCount() > 0) Motion.popIn(panel.getChildAt(0), 0.92f);
                }});
            }
        });
    }

    /** In the app: puts the recorded quick settings blur on a full screen view. */
    static boolean applySamsungBlur(View target, String recorded) {
        try {
            Class<?> builder = Class.forName("android.view.SemBlurInfo$Builder");
            Object b = builder.getConstructor(int.class).newInstance(0);
            JSONArray calls = new JSONArray(recorded == null || recorded.isEmpty() ? "[]" : recorded);
            int applied = 0;
            for (int i = 0; i < calls.length(); i++) {
                JSONArray one = calls.getJSONArray(i);
                String name = one.getString(0);
                if (name.equals("setBackgroundCornerRadius")) continue;
                Class<?>[] types = new Class<?>[one.length() - 1];
                Object[] args = new Object[one.length() - 1];
                for (int k = 1; k < one.length(); k++) {
                    String s = one.getString(k);
                    boolean whole = s.charAt(0) == 'i';
                    types[k - 1] = whole ? int.class : float.class;
                    args[k - 1] = whole ? (Object) Integer.parseInt(s.substring(1)) : (Object) Float.parseFloat(s.substring(1));
                }
                try { builder.getMethod(name, types).invoke(b, args); applied++; } catch (Throwable ignored) { }
            }
            if (applied == 0) { // nothing recorded yet: what the stock button editor uses
                builder.getMethod("setColorCurvePreset", int.class).invoke(b, 14);
                builder.getMethod("setRadius", int.class).invoke(b, 200);
            }
            Object info = builder.getMethod("build").invoke(b);
            View.class.getMethod("semSetBlurInfo", Class.forName("android.view.SemBlurInfo")).invoke(target, info);
            return true;
        } catch (Throwable t) {
            android.util.Log.i("QsPort", "Samsung blur unavailable: " + t);
            return false;
        }
    }
}
