package de.robv.android.xposed.callbacks;
import android.content.res.XResources;
public abstract class XC_InitPackageResources {
    public static class InitPackageResourcesParam { public String packageName; public XResources res; }
}
