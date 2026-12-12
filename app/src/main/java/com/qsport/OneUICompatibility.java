
package com.qsport;

import android.os.Build;
import java.lang.reflect.Method;

public final class OneUICompatibility {

    public static final int UNSUPPORTED = 0;
    public static final int EXPERIMENTAL = 1;
    public static final int SUPPORTED = 2;

    private static final String PROPERTY = "ro.build.version.oneui";

    private static int cachedVersion = -1;

    private OneUICompatibility() {}

    public static int getVersion() {
        if (cachedVersion != -1) return cachedVersion;

        try {
            Class<?> systemProperties =
                    Class.forName("android.os.SystemProperties");

            Method get = systemProperties.getMethod(
                    "get", String.class, String.class);

            String value = (String) get.invoke(
                    null, PROPERTY, "");

            if (value == null || value.trim().isEmpty()) {
                cachedVersion = 0;
                return 0;
            }

            value = value.trim();

            int version;

            if (value.matches("\\d+")) {
                int number = Integer.parseInt(value);
                version = number >= 10000
                        ? number / 10000
                        : number;
            } else {
                String major = value.split("\\.")[0];
                version = Integer.parseInt(major);
            }

            cachedVersion = version;
            return version;

        } catch (Throwable ignored) {
            cachedVersion = 0;
            return 0;
        }
    }

    public static int getStatus() {
        int version = getVersion();
    
        if (version == 9) return SUPPORTED;
        if (version == 7 || version == 8) return EXPERIMENTAL;
    
        return UNSUPPORTED;
    }

    public static boolean isSupported() {
        int version = getVersion();
        return version >= 7 && version <= 9;
    }

    public static boolean isPrimaryTarget() {
        return getStatus() == SUPPORTED;
    }

    public static String getVersionName() {
        int version = getVersion();

        return version == 0
                ? "Unknown / Non-One UI"
                : "One UI " + version;
    }

    public static String getStatusName() {
        switch (getStatus()) {
            case SUPPORTED:
                return "Supported · Tested on One UI 9";

            case EXPERIMENTAL:
                return "Experimental · Not fully tested";

            default:
                return "Unsupported · Module disabled";
        }
    }

    public static String getCompatibilityMessage() {
        switch (getStatus()) {
            case SUPPORTED:
                return "This device is running One UI 9. "
                        + "This is the primary target of QSport.";

            case EXPERIMENTAL:
                return "This device is running " + getVersionName()
                        + ". Experimental compatibility is provided, "
                        + "but some elements may be unresponsive, "
                        + "incompatible, or incorrectly styled.";

            default:
                return "QSport requires One UI 7 or newer. "
                        + "The module will refuse to hook System UI "
                        + "on this device.";
        }
    }
}
