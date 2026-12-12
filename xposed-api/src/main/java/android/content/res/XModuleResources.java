package android.content.res;
public class XModuleResources extends Resources {
    public XModuleResources(AssetManager assets, android.util.DisplayMetrics metrics, Configuration config) { super(assets, metrics, config); }
    public static XModuleResources createInstance(String path, XResources origRes) { return null; }
    public XResForwarder fwd(int id) { return null; }
}
