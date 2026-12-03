package com.sevtinge.hyperceiler.features.look;

import java.util.Locale;

/** LOOK section 7: which weight of the Google font a Xiaomi or AOSP font family name stands for. */
public final class FontNames {
    private FontNames() {
    }

    /** The weight (100 to 900) for a family name we replace, or null for any other name. */
    public static Integer weightFor(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (!(n.startsWith("sans-serif") || n.startsWith("miui") || n.startsWith("mipro") || n.startsWith("misans"))) {
            return null;
        }
        if (n.contains("mono")) {
            return null;
        }
        if (n.contains("extralight") || n.contains("extra-light")) return 200;
        if (n.contains("thin")) return 100;
        if (n.contains("light")) return 300;
        if (n.contains("demibold") || n.contains("semibold")) return 600;
        if (n.contains("medium")) return 500;
        if (n.contains("heavy")) return 800;
        if (n.contains("black")) return 900;
        if (n.contains("bold")) return 700;
        return 400;
    }
}
