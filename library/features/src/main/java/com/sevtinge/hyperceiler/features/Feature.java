package com.sevtinge.hyperceiler.features;

import java.util.List;

public final class Feature {
    /** How a feature is rendered on its section page. */
    public enum Kind { SWITCH, SCREEN }

    private final String id;
    private final String section;
    private final String target;
    private final List<String> keys;
    private final ScreenRef screen;
    private final List<String> hooks;
    private final FeatureStatus status;
    private final OsRange os;
    private final String note;
    private final String title;
    private final Kind kindOverride;
    private final boolean appSurface;
    private final String requires;

    Feature(String id, String section, String target, List<String> keys, ScreenRef screen,
            List<String> hooks, FeatureStatus status, OsRange os, String note, String title,
            Kind kindOverride, boolean appSurface, String requires) {
        this.id = id;
        this.section = section;
        this.target = target;
        this.keys = keys;
        this.screen = screen;
        this.hooks = hooks;
        this.status = status;
        this.os = os;
        this.note = note;
        this.title = title;
        this.kindOverride = kindOverride;
        this.appSurface = appSurface;
        this.requires = requires;
    }

    public String id() {
        return id;
    }

    public String section() {
        return section;
    }

    /** Package of the app the hooks attach to. */
    public String target() {
        return target;
    }

    /** Preference keys without the {@code prefs_key_} prefix; the first is the primary key. */
    public List<String> keys() {
        return keys;
    }

    public String primaryKey() {
        return keys.get(0);
    }

    /** Null for features whose row lives on an app page (see {@link #isAppSurface()}). */
    public ScreenRef screen() {
        return screen;
    }

    /** Fully qualified names of the hook rule classes, for lookup and status. */
    public List<String> hooks() {
        return hooks;
    }

    public FeatureStatus status() {
        return status;
    }

    public OsRange os() {
        return os;
    }

    public String note() {
        return note;
    }

    /**
     * Name of the feature as shown on a row that opens its screen; empty when the feature is drawn
     * as a single switch (that row takes its text from upstream's screen instead).
     */
    public String title() {
        return title;
    }

    /** Explicit kind from the registry, or null to derive it from the screen XML. */
    public Kind kindOverride() {
        return kindOverride;
    }

    /**
     * True when the row lives on an app-owned page that the registry does not filter.
     * Such a feature is listed for status only and is never hidden or reconciled.
     */
    public boolean isAppSurface() {
        return appSurface;
    }

    /** Package that must be installed and enabled for the feature to be shown; null when none. */
    public String requires() {
        return requires;
    }
}
