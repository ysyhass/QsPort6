package com.qsport;

import android.view.View;
import android.widget.FrameLayout;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Replaces B's Compose quick settings panel (SecQSPanelCompose) with {@link LegacyPanel}.
 * If anything fails the original Compose panel is left untouched.
 */
final class QsPanelHook {
    private QsPanelHook() {}

    private static volatile Object hostAdapter;
    private static volatile boolean installed;
    private static volatile Object splitHelper;

    static Object splitHelper() { return splitHelper; }

    private static volatile Object[] brightnessBarArgs;
    private static volatile Class<?> brightnessBarCls;
    private static volatile java.lang.ref.WeakReference<Object> stockBar;
    private static volatile boolean creatingCopy;

    /** The notification panel's own BrightnessBar (never one of our copies), or null. */
    static Object stockBrightnessBar() {
        java.lang.ref.WeakReference<Object> r = stockBar;
        return r == null ? null : r.get();
    }

    /**
     * Creates a second instance of SystemUI's own notification-panel BrightnessBar (Samsung slider + dots menu),
     * reusing the constructor arguments (singletons / factories) captured from the original one.
     */
    static Object newBrightnessBar() throws Exception {
        Object[] args = brightnessBarArgs;
        Class<?> c = brightnessBarCls;
        if (args == null || c == null) throw new IllegalStateException("BrightnessBar arguments not captured");
        creatingCopy = true;
        try { return c.getConstructors()[0].newInstance(args); }
        finally { creatingCopy = false; }
    }

    private static volatile Object sceneViewModel;
    static Object sceneViewModel() { return sceneViewModel; }

    /** Runs the original Compose attach (used for edit mode, which only exists in the Compose panel). */
    static void attachCompose(Object controller) {
        try {
            bypass = true;
            java.lang.reflect.Method m = controller.getClass().getDeclaredMethod("attachComposeView");
            m.setAccessible(true);
            m.invoke(controller);
        } catch (Throwable t) { LegacyPanel.log("compose attach failed: " + t); }
        finally { bypass = false; }
    }
    private static volatile boolean bypass;
    private static final Map<Object, LegacyPanel> PANELS = new WeakHashMap<>();

    static synchronized void install(final ClassLoader cl) {
        if (installed) return;
        try {
            cl.loadClass("com.android.systemui.qs.QSHostAdapter");
        } catch (Throwable notSystemUiLoader) { return; }
        installed = true;
        try {
            Class<?> hostCls = cl.loadClass("com.android.systemui.qs.QSHostAdapter");
            XposedBridge.hookAllConstructors(hostCls, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    hostAdapter = param.thisObject;
                }
            });

            try {
                Class<?> splitCls = cl.loadClass("com.android.systemui.shade.SecPanelSplitHelper");
                XposedBridge.hookAllConstructors(splitCls, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) { splitHelper = param.thisObject; }
                });
            } catch (Throwable t) { LegacyPanel.log("split helper hook failed: " + t); }

            try {
                // System UI narrows the panel to a fraction of the screen in landscape: use the full width on phones
                Class<?> picker = cl.loadClass("com.android.systemui.qs.panelresource.SecQSPanelResourceNormalPicker");
                XposedBridge.hookAllMethods(picker, "getPanelWidth", new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        android.content.Context c = (android.content.Context) param.args[0];
                        android.content.res.Configuration conf = c.getResources().getConfiguration();
                        if (conf.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                                && conf.smallestScreenWidthDp < 600) {
                            param.setResult(c.getResources().getDisplayMetrics().widthPixels);
                        }
                    }
                });
            } catch (Throwable t) { LegacyPanel.log("panel width hook failed: " + t); }

            BlurBridge.install(cl);
            BlurBridge.installVolumeMotion();
            NotificationPort.install(cl);
            PowerMenuPort.install();

            try {
                // One UI's own "Device control | Media output" bar, forced on under the brightness slider
                Class<?> mediaBar = cl.loadClass("com.android.systemui.qs.bar.MediaDevicesBar");
                XposedBridge.hookAllMethods(mediaBar, "updateBarVisibility", new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam param) {
                        XposedHelpers.setBooleanField(param.thisObject, "mIsAllowedOnPanel", true);
                        XposedHelpers.setBooleanField(param.thisObject, "mIsAllowedOnTop", true);
                    }
                });
                XposedBridge.hookAllMethods(mediaBar, "inflateViews", new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        try { XposedHelpers.callMethod(param.thisObject, "updateBarVisibility"); }
                        catch (Throwable t) { LegacyPanel.log("media devices bar: " + t); }
                    }
                });
            } catch (Throwable t) { LegacyPanel.log("media devices bar hook failed: " + t); }

            try {
                final Class<?> barCls = cl.loadClass("com.android.systemui.qs.bar.BrightnessBar");
                XposedBridge.hookAllConstructors(barCls, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        if (!creatingCopy) stockBar = new java.lang.ref.WeakReference<>(param.thisObject);
                        if (brightnessBarArgs == null) { brightnessBarArgs = param.args.clone(); brightnessBarCls = barCls; }
                    }
                });
            } catch (Throwable t) { LegacyPanel.log("brightness bar hook failed: " + t); }

            try {
                Class<?> vmCls = cl.loadClass("com.android.systemui.samsung.quicksetting.ui.panel.QuickSettingSceneViewModel");
                XposedBridge.hookAllConstructors(vmCls, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) { sceneViewModel = param.thisObject; }
                });
            } catch (Throwable t) { LegacyPanel.log("scene view model hook failed: " + t); }

            Class<?> compose = cl.loadClass("com.android.systemui.samsung.quicksetting.SecQSPanelCompose");
            XposedHelpers.findAndHookMethod(compose, "attachComposeView", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(final MethodHookParam param) {
                    if (bypass) return;
                    try {
                        Object host = hostAdapter;
                        if (host == null) { LegacyPanel.log("QSHostAdapter not captured, keeping Compose panel"); return; }
                        Object view = field(param.thisObject, "mView");
                        if (!(view instanceof FrameLayout)) { LegacyPanel.log("compose root not found"); return; }
                        Object adapter = field(param.thisObject, "composeAdapter");
                        if (adapter == null) { LegacyPanel.log("compose adapter not found"); return; }
                        LegacyPanel panel = new LegacyPanel(cl, host, adapter, (FrameLayout) view);
                        panel.setController(param.thisObject);
                        synchronized (PANELS) { PANELS.put(param.thisObject, panel); }
                        param.setResult(null); // skip Compose
                        final Object controller = param.thisObject;
                        panel.start(new Runnable() { @Override public void run() {
                            // tiles never loaded: bring the original Compose panel back
                            try {
                                bypass = true;
                                java.lang.reflect.Method m = controller.getClass().getDeclaredMethod("attachComposeView");
                                m.setAccessible(true);
                                m.invoke(controller);
                            } catch (Throwable t) { LegacyPanel.log("compose fallback failed: " + t); }
                            finally { bypass = false; }
                        }});
                    } catch (Throwable t) {
                        LegacyPanel.log("legacy panel failed, keeping Compose: " + t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(compose, "onViewDetached", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    LegacyPanel p;
                    synchronized (PANELS) { p = PANELS.remove(param.thisObject); }
                    if (p != null) p.stop();
                }
            });
            LegacyPanel.log("panel hook installed");
        } catch (Throwable t) {
            LegacyPanel.log("panel hook install failed: " + t);
        }
    }

    private static Object field(Object o, String name) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); }
            catch (NoSuchFieldException ignored) { }
        }
        return null;
    }
}
