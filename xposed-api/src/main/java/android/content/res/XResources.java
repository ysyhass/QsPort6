package android.content.res;
public class XResources extends Resources {
    public XResources(AssetManager assets, android.util.DisplayMetrics metrics, Configuration config) { super(assets, metrics, config); }
    public void setReplacement(String fullName, Object replacement) {}
    public void setReplacement(String pkg, String type, String name, Object replacement) {}
    public static class DimensionReplacement { public DimensionReplacement(float value, int unit) {} }
}
