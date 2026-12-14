package com.qsport;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Swaps System UI icons for the bundled One UI ones (ic_oui_*). No match keeps System UI's own icon. */
final class IconPack {
    /** System UI names (after stripping) that the icon set calls something else. */
    private static final Map<String, String> ALIAS = new HashMap<>();
    static {
        for (String pair : ("auto_rotate=rotate battery_saver=save_battery power_saver=save_battery "
                + "hotspot=mobile_hotspot data_connection=mobile_data light_dark_theme=dark "
                + "nightlight=eye_comfort_shield blue_light_filter=eye_comfort_shield dnd=do_not_disturb "
                + "donot_disturb=do_not_disturb screen_record=video_capture invert_colors=color_inversion "
                + "setting=settings footer_settings=settings footer_power=power brightness2=brightness "
                + "cast=smart_view device_control=control_device notification_bell=notification "
                + "volume_media=media_volume volume_media_mute=sound_mute volume_ringer=sound "
                + "volume_ringer_mute=sound_mute volume_ringer_vibrate=sound_vibrate "
                + "notifications_off=sound_mute volume_off=sound_mute airplane=airplane_mode hotspot_mode=mobile_hotspot "
                + "camera_access=camera").split(" ")) {
            String[] p = pair.split("=");
            ALIAS.put(p[0], p[1]);
        }
    }

    private static final Map<Integer, String> names = new HashMap<>(); // id -> icon name, "" for none

    /** Icon names to try, best first. Empty for animation frames and level icons, which must stay as they are. */
    static String[] candidates(String res) {
        if (res.matches(".*_[0-9]+$")) return new String[0];
        String n = res.replaceFirst("^(ic_quick_panel_icon_|quick_panel_icon_|tw_ic_ab_|tw_ic_|ic_qs_|qs_|sec_|ic_)", "")
                .replaceFirst("_(mtrl|solid)$", "");
        if (ALIAS.containsKey(n)) return new String[]{ALIAS.get(n)}; // whole-name aliases, e.g. volume_off
        boolean off = n.endsWith("_off");
        n = n.replaceFirst("_(on|off|dim)$", "").replaceFirst("_icon$", "");
        String mapped = ALIAS.containsKey(n) ? ALIAS.get(n) : n;
        return off ? new String[]{mapped + "_off", mapped} : new String[]{mapped};
    }

    static void install() {
        XposedBridge.hookAllMethods(Resources.class, "loadDrawable", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                try {
                    Object original = p.getResult();
                    if (!(original instanceof Drawable) || p.args.length < 2 || !(p.args[1] instanceof Integer)) return;
                    Drawable swap = swap((Resources) p.thisObject, (Integer) p.args[1], (Drawable) original);
                    if (swap != null) p.setResult(swap);
                } catch (Throwable ignored) {
                    // an icon must never take System UI down
                }
            }
        });
    }

    private static Drawable swap(Resources res, int id, Drawable original) {
        if ((id >>> 24) != 0x7f || !Config.TARGET.equals(res.getResourcePackageName(id))) return null;
        String entry = res.getResourceEntryName(id);
        // animated icons elsewhere may be cast to their class; quick settings only checks for Animatable
        if (original instanceof Animatable && !entry.startsWith("qs_") && !entry.startsWith("quick_panel")) return null;
        Drawable icon = null;
        String known;
        synchronized (names) { known = names.get(id); }
        if (known == null) {
            known = "";
            for (String c : candidates(entry)) {
                icon = MainHook.moduleDrawable("ic_oui_" + c, null);
                if (icon != null) { known = "ic_oui_" + c; break; }
            }
            synchronized (names) { names.put(id, known); }
        } else if (!known.isEmpty()) {
            icon = MainHook.moduleDrawable(known, null);
        }
        if (icon == null) return null;
        int w = original.getIntrinsicWidth(), h = original.getIntrinsicHeight();
        icon = icon.mutate();
        icon.setTint(cachedColor(id, original)); // views that tint their icons still override this
        if (w <= 0 || h <= 0) return icon;
        LayerDrawable sized = new LayerDrawable(new Drawable[]{icon});
        sized.setLayerSize(0, w, h);
        sized.setLayerGravity(0, Gravity.FILL);
        return sized;
    }

    private static final Map<Integer, Integer> colors = new HashMap<>();

    private static int cachedColor(int id, Drawable d) {
        synchronized (colors) {
            Integer c = colors.get(id);
            if (c != null) return c;
        }
        int c = colorOf(d);
        synchronized (colors) { colors.put(id, c); }
        return c;
    }

    /** Average colour of what the original draws; white if it draws nothing yet. */
    private static int colorOf(Drawable d) {
        Bitmap b = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, 24, 24);
        d.draw(new Canvas(b));
        long r = 0, g = 0, bl = 0, n = 0;
        for (int x = 0; x < 24; x++) {
            for (int y = 0; y < 24; y++) {
                int c = b.getPixel(x, y);
                if (Color.alpha(c) < 128) continue;
                r += Color.red(c); g += Color.green(c); bl += Color.blue(c); n++;
            }
        }
        b.recycle();
        return n == 0 ? Color.WHITE : Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n));
    }
}
