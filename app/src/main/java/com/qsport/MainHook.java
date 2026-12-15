
package com.qsport;

import android.app.Application;
import android.app.Instrumentation;
import android.content.ComponentCallbacks2;
import android.content.res.Configuration;
import android.content.res.XModuleResources;
import android.content.res.XResForwarder;
import android.content.res.XResources;

import de.robv.android.xposed.IXposedHookInitPackageResources;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_InitPackageResources;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookZygoteInit,
        IXposedHookInitPackageResources,
        IXposedHookLoadPackage {

    private static final String MODULE_PKG = "com.qsport.oneui6qs";

    private static String modulePath;
    private static volatile XModuleResources modRes;

    private static boolean compatibilityChecked;
    private static boolean compatible;

    private static synchronized boolean checkCompatibility() {
        if (compatibilityChecked) return compatible;

        int version = OneUICompatibility.getVersion();

        compatible = OneUICompatibility.isSupported();
        compatibilityChecked = true;

        XposedBridge.log("[QsPort] Detected: "
                + OneUICompatibility.getVersionName());

        XposedBridge.log("[QsPort] Compatibility: "
                + OneUICompatibility.getStatusName());

        if (!compatible) {
            XposedBridge.log("[QsPort] BLOCKED: "
                    + "Supported: One UI 7, 8 and 9. Detected: " + OneUICompatibility.getVersionName() + ". "
                    + "No hooks or resource replacements will be applied.");
        }

        return compatible;
    }

    static android.graphics.drawable.Drawable moduleDrawable(
            String name,
            android.content.res.Resources.Theme theme) {

        XModuleResources m = modRes;

        if (m == null) return null;

        try {
            int id = m.getIdentifier(name, "drawable", MODULE_PKG);
            return id == 0 ? null : m.getDrawable(id, theme);
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    public void initZygote(StartupParam startupParam) {
        modulePath = startupParam.modulePath;
    }

    @Override
    public void handleInitPackageResources(
            XC_InitPackageResources.InitPackageResourcesParam p) {

        if (!Config.TARGET.equals(p.packageName)) return;

        if (!checkCompatibility()) return;

        int dimens = 0;
        int colors = 0;
        int drawables = 0;

        try {
            XModuleResources mod =
                    XModuleResources.createInstance(modulePath, p.res);

            modRes = mod;

            if (Config.APPLY_DIMENS) {
                for (Object[] d : Replacements.DIMENS) {
                    try {
                        p.res.setReplacement(
                                Config.TARGET,
                                "dimen",
                                (String) d[0],
                                new XResources.DimensionReplacement(
                                        (Float) d[1],
                                        (Integer) d[2]));

                        dimens++;
                    } catch (Throwable ignored) {}
                }
            }

            if (Config.APPLY_COLORS) {
                for (String name : Replacements.COLORS) {
                    if (forward(p.res, mod, "color", name)) {
                        colors++;
                    }
                }
            }

            if (Config.APPLY_DRAWABLES) {
                for (String name : Replacements.DRAWABLES) {
                    if (forward(p.res, mod, "drawable", name)) {
                        drawables++;
                    }
                }
            }

        } catch (Throwable t) {
            XposedBridge.log("[QsPort] Resource init failed: " + t);
            return;
        }

        XposedBridge.log("[QsPort] Applied: dimens=" + dimens
                + " colors=" + colors
                + " drawables=" + drawables);
    }

    private static boolean forward(
            XResources res,
            XModuleResources mod,
            String type,
            String name) {

        try {
            int id = mod.getIdentifier(name, type, MODULE_PKG);

            if (id == 0) return false;

            XResForwarder fwd = mod.fwd(id);

            res.setReplacement(Config.TARGET, type, name, fwd);

            return true;

        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void handleLoadPackage(
            XC_LoadPackage.LoadPackageParam lp) {

        if (!Config.TARGET.equals(lp.packageName)) return;

        if (!checkCompatibility()) return;

        XposedBridge.log("[QsPort] Installing System UI hooks.");

        IconPack.install();

        if (Config.USE_LEGACY_PANEL) {
            QsPanelHook.install(lp.classLoader);
        }

        try {
            XposedHelpers.findAndHookMethod(
                    Instrumentation.class,
                    "callApplicationOnCreate",
                    Application.class,
                    new XC_MethodHook() {

                        @Override
                        protected void afterHookedMethod(
                                MethodHookParam param) {

                            final Application app =
                                    (Application) param.args[0];

                            if (!Config.TARGET.equals(
                                    app.getPackageName())) return;

                            app.registerComponentCallbacks(
                                    new ComponentCallbacks2() {

                                @Override
                                public void onConfigurationChanged(
                                        Configuration c) {
                                    sync(app);
                                }

                                @Override
                                public void onLowMemory() {}

                                @Override
                                public void onTrimMemory(int level) {}
                            });

                            sync(app);
                        }
                    });

        } catch (Throwable t) {
            XposedBridge.log(
                    "[QsPort] Configuration sync hook failed: " + t);
        }
    }

    private static void sync(Application app) {
        XModuleResources mod = modRes;

        if (mod == null) return;

        try {
            mod.updateConfiguration(
                    app.getResources().getConfiguration(),
                    app.getResources().getDisplayMetrics());

        } catch (Throwable ignored) {}
    }
}
