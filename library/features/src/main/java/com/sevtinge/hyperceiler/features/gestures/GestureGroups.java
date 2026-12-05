/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.gestures;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * B6: the home-screen gesture groups. Each group is one switch (default off) and one rule class that carries its hook status.
 * Pure data and decisions only: which groups exist, which need which, and which package runs which side.
 */
public final class GestureGroups {
    /** Which process a group is installed into. */
    public enum Side {
        /** MiuiHome itself (and the global launcher): the gestures and recents live here. */
        MIUI_HOME,
        /** The third-party default launcher: it reports its icons and hands taps over. */
        LAUNCHER
    }

    /** One group: its switch key, the rule class that reports its status, where it runs and what it needs. */
    public record Group(String key, String ruleClass, Side side, List<String> requires) {
    }

    public static final String DEFAULT_HOME = "gestures_default_home";
    public static final String STAYS_ALIVE = "gestures_stays_alive";
    public static final String APP_THREAD = "gestures_app_thread";
    public static final String TRACKING = "gestures_tracking";
    public static final String LAUNCHER_LIFECYCLE = "gestures_launcher_lifecycle";
    public static final String HOME_HANDOFF = "gestures_home_handoff";
    public static final String LEAVING_RECENTS = "gestures_leaving_recents";
    public static final String GESTURE_SETTING = "gestures_setting";
    public static final String ICON_TARGET = "gestures_icon_target";
    public static final String FLOATING_ICON = "gestures_floating_icon";
    public static final String ICON_SLOT = "gestures_icon_slot";
    public static final String WALLPAPER_ZOOM = "gestures_wallpaper_zoom";
    public static final String PICTURE_TOUCHES = "gestures_picture_touches";
    public static final String LIGHT_DESKTOP = "gestures_light_desktop";
    public static final String NO_DOCK = "gestures_no_dock";
    public static final String LAUNCHER_ICONS = "gestures_launcher_icons";
    public static final String LAUNCHER_HANDOVER = "gestures_launcher_handover";
    public static final String LAUNCHER_WALLPAPER = "gestures_launcher_wallpaper";

    /** Where the rule classes live (library/libhook, one declaration each; the registry test checks it). */
    public static final String RULE_PACKAGE = "com.sevtinge.hyperceiler.libhook.gestures";

    /** MiuiHome processes. */
    public static final Set<String> HOST_PACKAGES = Set.of("com.miui.home", "com.mi.android.globallauncher");
    /** Third-party launchers the launcher side is known to work in. Nothing else gets those hooks. */
    public static final Set<String> LAUNCHER_PACKAGES = Set.of("ginlemon.flowerfree", "app.lawnchair");

    /** In install order: every group comes after the groups it requires. */
    private static final List<Group> ALL = List.of(
        group(DEFAULT_HOME, "DefaultHomeFlag", Side.MIUI_HOME),
        group(STAYS_ALIVE, "LauncherStaysAlive", Side.MIUI_HOME, DEFAULT_HOME),
        group(APP_THREAD, "AppThreadFix", Side.MIUI_HOME),
        group(TRACKING, "GestureTracking", Side.MIUI_HOME, DEFAULT_HOME),
        group(LAUNCHER_LIFECYCLE, "LauncherLifecycle", Side.MIUI_HOME, STAYS_ALIVE),
        group(HOME_HANDOFF, "HomeHandoff", Side.MIUI_HOME, LAUNCHER_LIFECYCLE),
        group(LEAVING_RECENTS, "LeavingRecents", Side.MIUI_HOME, LAUNCHER_LIFECYCLE),
        group(GESTURE_SETTING, "GestureSetting", Side.MIUI_HOME, DEFAULT_HOME),
        group(ICON_TARGET, "IconTarget", Side.MIUI_HOME, DEFAULT_HOME),
        group(FLOATING_ICON, "FloatingIcon", Side.MIUI_HOME, ICON_TARGET),
        group(ICON_SLOT, "IconSlot", Side.MIUI_HOME, DEFAULT_HOME),
        group(WALLPAPER_ZOOM, "WallpaperZoom", Side.MIUI_HOME, DEFAULT_HOME),
        group(PICTURE_TOUCHES, "PictureTouches", Side.MIUI_HOME, LAUNCHER_LIFECYCLE),
        group(LIGHT_DESKTOP, "LightDesktop", Side.MIUI_HOME, LAUNCHER_LIFECYCLE),
        group(NO_DOCK, "NoDock", Side.MIUI_HOME, DEFAULT_HOME),
        group(LAUNCHER_ICONS, "LauncherIcons", Side.LAUNCHER),
        group(LAUNCHER_HANDOVER, "LauncherHandover", Side.LAUNCHER, LAUNCHER_ICONS),
        group(LAUNCHER_WALLPAPER, "LauncherWallpaper", Side.LAUNCHER));

    private GestureGroups() {
    }

    private static Group group(String key, String ruleClass, Side side, String... requires) {
        return new Group(key, ruleClass, side, List.of(requires));
    }

    public static List<Group> all() {
        return ALL;
    }

    public static Group byKey(String key) {
        for (Group g : ALL) {
            if (g.key().equals(key)) return g;
        }
        throw new IllegalArgumentException("no gesture group " + key);
    }

    /** The id the hook status uses for a group: its rule class, fully qualified. */
    public static String ruleId(String key) {
        return RULE_PACKAGE + "." + byKey(key).ruleClass();
    }

    /** Which side of the gestures a package runs, or null for a package that takes no part. */
    public static Side sideOf(String pkg) {
        if (pkg == null) return null;
        if (HOST_PACKAGES.contains(pkg)) return Side.MIUI_HOME;
        if (LAUNCHER_PACKAGES.contains(pkg)) return Side.LAUNCHER;
        return null;
    }

    /**
     * The groups of {@code side} that install: switched on, with everything they need installing too (all the way down).
     * Keys come back in install order. A group whose need is off or missing stays out, so no group ever runs on top of a
     * hook it assumes.
     */
    public static Set<String> runnable(Side side, Predicate<String> switchedOn) {
        Set<String> run = new LinkedHashSet<>();
        for (Group g : ALL) {
            if (g.side() != side || !switchedOn.test(g.key())) continue;
            if (run.containsAll(g.requires())) run.add(g.key());
        }
        return run;
    }

    /**
     * The first group {@code g} needs that did not install, or null when everything it needs is in. Asked while installing,
     * with the groups that really installed: a group whose hooks did not all go in is no use to the ones built on it, whatever
     * the switches say.
     */
    public static String missingNeed(Group g, Set<String> installed) {
        for (String need : g.requires()) {
            if (!installed.contains(need)) return need;
        }
        return null;
    }

    /** The switched-on groups of {@code side} that cannot run because something they need is off, for the log. */
    public static List<String> blocked(Side side, Predicate<String> switchedOn) {
        Set<String> run = runnable(side, switchedOn);
        List<String> out = new ArrayList<>();
        for (Group g : ALL) {
            if (g.side() == side && switchedOn.test(g.key()) && !run.contains(g.key())) out.add(g.key());
        }
        return out;
    }
}
