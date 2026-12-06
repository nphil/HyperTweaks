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
    public static final String ITEM_ROWS = "look_item_rows";
    public static final String ITEM_CC = "look_item_cc";
    public static final String ITEM_CONTROLS = "look_item_controls";
    public static final String ITEM_TITLE = "look_item_title";
    public static final String ITEM_CHEVRONS = "look_item_chevrons";
    public static final String ITEM_HEADERS = "look_item_headers";
    public static final String ITEM_POWER = "look_item_power";
    public static final String ITEM_LOCK = "look_item_lock";
    public static final String ITEM_MOTION = "look_item_motion";
    public static final String ITEM_PANES = "look_item_panes";
    /** Items that are a surface of their own in a host that has no other (recents, Security Center pages, share sheet) or of SystemUI (status bar). */
    public static final String ITEM_RECENTS = "look_item_recents";
    public static final String ITEM_SECURITY = "look_item_security";
    public static final String ITEM_BATTERY = "look_item_battery";
    public static final String ITEM_STATUSICONS = "look_item_statusicons";
    public static final String ITEM_SHARE = "look_item_share";
    /** The PIN pad's digit keys (a part of the lock screen with a switch of its own; runs only while the lock surface is on). */
    public static final String ITEM_UNLOCK_PAD = "look_item_unlock_pad";
    /** Pull-down strength sliders (B12g): the switch applies the two values below to the shade and the Control Center. 0 to 100; 50 = the pack's own value. */
    public static final String ITEM_PULLDOWN = "look_item_pulldown";
    public static final String PULLDOWN_BLUR = "look_pulldown_blur";
    public static final String PULLDOWN_TINT = "look_pulldown_tint";
    /** Pref key holding the verified record of a table (written by the app after the digest check). */
    public static final String RECORD_PREFIX = "look_verified_";
    /** Pref key of the design pack (a string, not a switch) and the pack used when it is not set. */
    public static final String PACK = "look_pack";
    public static final String DEFAULT_PACK = "material3e";

    public static final String SETTINGS = "com.android.settings";
    public static final String SYSTEMUI = "com.android.systemui";
    /** The Control Center and volume panel plugin that runs inside the SystemUI process, and its table. */
    public static final String PLUGIN = "miui.systemui.plugin";
    public static final String PLUGIN_TABLE = "plugin";
    /** The launcher (recents), Security Center and the share sheet (Xiaomi's chooser) are hosts of their own, each with its own table. */
    public static final String HOME = "com.miui.home";
    public static final String SECURITY = "com.miui.securitycenter";
    public static final String CHOOSER = "com.android.intentresolver";

    /** Every switch that can turn a look on, for the places that read them all. */
    public static final List<String> ALL_KEYS = List.of(MASTER, SURFACE_SETTINGS, SURFACE_DIALOGS, SURFACE_SHADE, SURFACE_CC,
        SURFACE_VOLUME, LAYER_COLORS, LAYER_SHAPES, LAYER_TYPE, ITEM_ICONS, ITEM_DIALOG_BUTTONS, ITEM_ROWS, ITEM_CC,
        ITEM_CONTROLS, ITEM_TITLE, ITEM_CHEVRONS, ITEM_HEADERS, ITEM_POWER, ITEM_LOCK, ITEM_MOTION, ITEM_PANES,
        ITEM_RECENTS, ITEM_SECURITY, ITEM_BATTERY, ITEM_STATUSICONS, ITEM_SHARE, ITEM_PULLDOWN, ITEM_UNLOCK_PAD);

    /**
     * One style table: its name (the file and the record key) and the package whose APK files it fingerprints. The hooked process never
     * asks the package manager about the package (a binder call that took 1 to 3 s while the system was busy, 1.4 ms when it was not):
     * the file size and time of the loaded APK are compared with the verified record instead.
     */
    public record Target(String table, String apkPackage) {
    }

    private LookSwitches() {
    }

    /**
     * The surfaces a host process can show, as (switch key, surface name in the tables). SystemUI hosts six: the power key menu and the lock screen are
     * surfaces of their own and their switches are the items', so neither depends on the volume panel. Settings has its two-pane layout as a surface of its own for the same reason.
     */
    private static List<String[]> surfaceKeys(String pkg) {
        if (SETTINGS.equals(pkg)) {
            return List.<String[]>of(new String[]{SURFACE_SETTINGS, "settings"}, new String[]{ITEM_PANES, "panes"});
        }
        if (SYSTEMUI.equals(pkg)) {
            return List.<String[]>of(new String[]{SURFACE_DIALOGS, "dialogs"}, new String[]{SURFACE_SHADE, "shade"},
                new String[]{SURFACE_CC, "cc"}, new String[]{SURFACE_VOLUME, "volume"}, new String[]{ITEM_POWER, "power"}, new String[]{ITEM_LOCK, "lock"},
                new String[]{ITEM_BATTERY, "battery"}, new String[]{ITEM_STATUSICONS, "statusicons"});
        }
        if (HOME.equals(pkg)) {
            return List.<String[]>of(new String[]{ITEM_RECENTS, "recents"});
        }
        if (SECURITY.equals(pkg)) {
            return List.<String[]>of(new String[]{ITEM_SECURITY, "security"});
        }
        if (CHOOSER.equals(pkg)) {
            return List.<String[]>of(new String[]{ITEM_SHARE, "share"});
        }
        return List.of();
    }

    /**
     * True when a process is the one that shows the look's surfaces: the package's main process, or for the share sheet the
     * {@code :chooser} process (Xiaomi's chooser activity runs there, the main process never shows it).
     */
    public static boolean isSurfaceProcess(String pkg, String process) {
        return process != null && (process.equals(pkg) || (CHOOSER.equals(pkg) && process.equals(pkg + ":chooser")));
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
            return List.of(new Target("settings", SETTINGS));
        }
        if (SYSTEMUI.equals(pkg)) {
            return List.of(new Target("systemui", SYSTEMUI), new Target(PLUGIN_TABLE, PLUGIN));
        }
        if (HOME.equals(pkg)) {
            return List.of(new Target("home", HOME));
        }
        if (SECURITY.equals(pkg)) {
            return List.of(new Target("securitycenter", SECURITY));
        }
        if (CHOOSER.equals(pkg)) {
            return List.of(new Target("intentresolver", CHOOSER));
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

    /** The key of one table's record as stored before packs (read only while a host has no set record, see {@link LookRecordSet}). */
    public static String recordKey(String table) {
        return RECORD_PREFIX + table;
    }

    /** The key of a host's record set: every table of the process in one value, so a process never reads half of a write. */
    public static String setKey(String hostPackage) {
        return RECORD_PREFIX + "set_" + hostPackage;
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
     * off), and only the items whose own switch is on. Item names: {@code icons} (Settings main-list icons), {@code dialogbuttons} (Settings dialog buttons), {@code rows} (Settings rows as separate cards), {@code controls} (switch handles), {@code title} (large page title), {@code chevrons} (Wi-Fi details button), {@code headers} (list headers),
     * {@code cc} (Control Center in the palette; needs the Control Center surface itself), {@code volume} (the volume panel's track, fill and icon
     * colours from the pack; part of the volume surface, which has no item switch of its own: size without colours would be a half-converted
     * panel), {@code power} (the stock Android power menu; the power surface itself), {@code lock} (the lock screen clock, date and cards; the lock surface itself), {@code unlockpad} (the PIN pad's round digit keys; needs the lock surface and its own switch), {@code panes} (Settings' two-pane layout: left backdrop and no divider; the panes surface itself), {@code motion} (Material 3 Expressive springs in the surfaces that are on: Settings, the shade, the Control Center).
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
        if (SETTINGS.equals(pkg) && on.test(ITEM_ROWS)) {
            items.add("rows");
        }
        if (SETTINGS.equals(pkg) && on.test(ITEM_CONTROLS)) {
            items.add("controls");
        }
        if (SETTINGS.equals(pkg) && on.test(ITEM_TITLE)) {
            items.add("title");
        }
        if (SETTINGS.equals(pkg) && on.test(ITEM_CHEVRONS)) {
            items.add("chevrons");
        }
        if (SETTINGS.equals(pkg) && on.test(ITEM_HEADERS)) {
            items.add("headers");
        }
        if (SYSTEMUI.equals(pkg) && on.test(ITEM_CC) && activeSurfaces(pkg, on).contains("cc")) {
            items.add("cc");
        }
        if (SYSTEMUI.equals(pkg) && activeSurfaces(pkg, on).contains("volume")) {
            items.add("volume");
        }
        if (SYSTEMUI.equals(pkg) && activeSurfaces(pkg, on).contains("power")) {
            items.add("power");
        }
        if (SYSTEMUI.equals(pkg) && activeSurfaces(pkg, on).contains("lock")) {
            items.add("lock");
        }
        if (SYSTEMUI.equals(pkg) && activeSurfaces(pkg, on).contains("lock") && on.test(ITEM_UNLOCK_PAD)) {
            items.add("unlockpad");
        }
        if (SETTINGS.equals(pkg) && activeSurfaces(pkg, on).contains("panes")) {
            items.add("panes");
        }
        if (SECURITY.equals(pkg) && activeSurfaces(pkg, on).contains("security")) {
            items.addAll(List.of("rows", "controls", "title", "headers", "dialogbuttons"));
        }
        if (HOME.equals(pkg) && activeSurfaces(pkg, on).contains("recents")) {
            items.add("recents");
        }
        if (CHOOSER.equals(pkg) && activeSurfaces(pkg, on).contains("share")) {
            items.add("share");
        }
        if (SYSTEMUI.equals(pkg) && activeSurfaces(pkg, on).contains("battery")) {
            items.add("battery");
        }
        if (SYSTEMUI.equals(pkg) && activeSurfaces(pkg, on).contains("statusicons")) {
            items.add("statusicons");
        }
        if ((SETTINGS.equals(pkg) || SYSTEMUI.equals(pkg)) && on.test(ITEM_MOTION)) {
            items.add("motion");
        }
        return items;
    }
}
