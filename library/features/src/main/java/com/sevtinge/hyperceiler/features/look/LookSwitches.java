package com.sevtinge.hyperceiler.features.look;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;

/** S4: the switches of the look. All default off; off means nothing is loaded, hooked or opened. */
public final class LookSwitches {
    public static final String MASTER = "look_master";
    public static final String SURFACE_SETTINGS = "look_surface_settings";
    public static final String LAYER_COLORS = "look_layer_colors";
    public static final String LAYER_SHAPES = "look_layer_shapes";
    public static final String LAYER_TYPE = "look_layer_type";
    /** Pref key holding the verified record of a surface (written by the app after the digest check). */
    public static final String RECORD_PREFIX = "look_verified_";

    private LookSwitches() {
    }

    public static String surfaceKey(String pkg) {
        return "com.android.settings".equals(pkg) ? SURFACE_SETTINGS : null;
    }

    /** Table surface name of a package ("settings"), or null when the look has no surface there. */
    public static String surfaceName(String pkg) {
        return "com.android.settings".equals(pkg) ? "settings" : null;
    }

    public static String recordKey(String surface) {
        return RECORD_PREFIX + surface;
    }

    /** Layers to apply for a package: empty when the master, the surface or every layer switch is off. */
    public static Set<String> activeLayers(String pkg, Predicate<String> on) {
        String surface = surfaceKey(pkg);
        if (surface == null || !on.test(MASTER) || !on.test(surface)) {
            return Collections.emptySet();
        }
        Set<String> layers = new LinkedHashSet<>();
        if (on.test(LAYER_COLORS)) {
            layers.add(StyleTable.LAYER_COLORS);
        }
        if (on.test(LAYER_SHAPES)) {
            layers.add(StyleTable.LAYER_SHAPES);
        }
        if (on.test(LAYER_TYPE)) {
            layers.add(StyleTable.LAYER_TYPE);
        }
        return layers;
    }
}
