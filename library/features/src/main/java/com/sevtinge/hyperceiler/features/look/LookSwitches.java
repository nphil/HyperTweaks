package com.sevtinge.hyperceiler.features.look;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** S4: the switches of the look. All default off; off means nothing is loaded, hooked or opened. */
public final class LookSwitches {
    public static final String MASTER = "look_master";
    public static final String SURFACE_SETTINGS = "look_surface_settings";
    public static final String SURFACE_DIALOGS = "look_surface_dialogs";
    public static final String SURFACE_SHADE = "look_surface_shade";
    public static final String SURFACE_CC = "look_surface_cc";
    public static final String SURFACE_VOLUME = "look_surface_volume";
    public static final String LAYER_COLORS = "look_layer_colors";
    public static final String LAYER_SHAPES = "look_layer_shapes";
    public static final String LAYER_TYPE = "look_layer_type";
    /** T3 items (LOOK section 9): one switch each; an item runs only where the look itself is applied. */
    public static final String ITEM_ICONS = "look_item_icons";
    public static final String ITEM_DIALOG_BUTTONS = "look_item_dialogbuttons";
    public static final String ITEM_CC = "look_item_cc";
    /** Pref key holding the verified record of a table (written by the app after the digest check). */
    public static final String RECORD_PREFIX = "look_verified_";

    public static final String SETTINGS = "com.android.settings";
    public static final String SYSTEMUI = "com.android.systemui";
    /** The Control Center and volume panel plugin that runs inside the SystemUI process, and its table. */
    public static final String PLUGIN = "miui.systemui.plugin";
    public static final String PLUGIN_TABLE = "plugin";

    /** Every switch that can turn a look on, for the places that read them all. */
    public static final List<String> ALL_KEYS = List.of(MASTER, SURFACE_SETTINGS, SURFACE_DIALOGS, SURFACE_SHADE, SURFACE_CC,
        SURFACE_VOLUME, LAYER_COLORS, LAYER_SHAPES, LAYER_TYPE, ITEM_ICONS, ITEM_DIALOG_BUTTONS, ITEM_CC);

    /**
     * One style table: its name (the file and the record key), the package whose APK files it fingerprints, and whether the hooked
     * process asks the package manager about that package at start (a binder call that can take a second while the system is busy;
     * a system app without splits is identified by the size and time of the file the process loads, which is always compared).
     */
    public record Target(String table, String apkPackage, boolean askPackageManager) {
    }

    private LookSwitches() {
    }

    /** The surfaces a host process can show, as (switch key, surface name in the tables). SystemUI hosts four. */
    private static List<String[]> surfaceKeys(String pkg) {
        if (SETTINGS.equals(pkg)) {
            return List.<String[]>of(new String[]{SURFACE_SETTINGS, "settings"});
        }
        if (SYSTEMUI.equals(pkg)) {
            return List.<String[]>of(new String[]{SURFACE_DIALOGS, "dialogs"}, new String[]{SURFACE_SHADE, "shade"},
                new String[]{SURFACE_CC, "cc"}, new String[]{SURFACE_VOLUME, "volume"});
        }
        return List.of();
    }

    /** True when the look has at least one surface in this package. */
    public static boolean hasSurface(String pkg) {
        return !surfaceKeys(pkg).isEmpty();
    }

    /**
     * The tables a process needs, in order. SystemUI's Control Center and volume panel live in a plugin APK ({@code miui.systemui.plugin})
     * that runs inside the SystemUI process and has its own table next to SystemUI's.
     */
    public static List<Target> targets(String pkg) {
        if (SETTINGS.equals(pkg)) {
            return List.of(new Target("settings", SETTINGS, true));
        }
        if (SYSTEMUI.equals(pkg)) {
            return List.of(new Target("systemui", SYSTEMUI, false), new Target(PLUGIN_TABLE, PLUGIN, false));
        }
        return List.of();
    }

    /**
     * The tables a process needs with the surfaces that are on: the plugin APK's table is only part of it while the Control Center or
     * volume surface is on, so a plugin that changed never takes the other surfaces down with it.
     */
    public static List<Target> targets(String pkg, Set<String> surfaces) {
        List<Target> all = targets(pkg);
        if (!SYSTEMUI.equals(pkg) || surfaces.contains("cc") || surfaces.contains("volume")) {
            return all;
        }
        return all.stream().filter(t -> !PLUGIN_TABLE.equals(t.table())).toList();
    }

    public static String recordKey(String table) {
        return RECORD_PREFIX + table;
    }

    /** Surfaces switched on for a package: empty when the master is off. */
    public static Set<String> activeSurfaces(String pkg, Predicate<String> on) {
        if (!on.test(MASTER)) {
            return Collections.emptySet();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String[] k : surfaceKeys(pkg)) {
            if (on.test(k[0])) {
                out.add(k[1]);
            }
        }
        return out;
    }

    /** Layers to apply for a package: empty when the master is off, no surface is on, or every layer switch is off. */
    public static Set<String> activeLayers(String pkg, Predicate<String> on) {
        if (activeSurfaces(pkg, on).isEmpty()) {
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

    /**
     * The T3 items to run in a package: only where the look has a surface and a layer switched on (an item never runs on a surface that is
     * off), and only the items whose own switch is on. Item names: {@code icons} (Settings main-list icons), {@code dialogbuttons} (Settings dialog buttons),
     * {@code cc} (Control Center in the palette; needs the Control Center surface itself).
     */
    public static Set<String> activeItems(String pkg, Predicate<String> on) {
        if (activeLayers(pkg, on).isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> items = new LinkedHashSet<>();
        if (SETTINGS.equals(pkg) && on.test(ITEM_ICONS)) {
            items.add("icons");
        }
        if (SETTINGS.equals(pkg) && on.test(ITEM_DIALOG_BUTTONS)) {
            items.add("dialogbuttons");
        }
        if (SYSTEMUI.equals(pkg) && on.test(ITEM_CC) && activeSurfaces(pkg, on).contains("cc")) {
            items.add("cc");
        }
        return items;
    }
}
