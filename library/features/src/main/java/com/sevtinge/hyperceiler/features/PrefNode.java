package com.sevtinge.hyperceiler.features;

import java.util.List;

/** One element of an upstream preference screen, reduced to what the registry rules need. */
public final class PrefNode {
    private final String key;
    private final String tag;
    private final List<String> dependencies;
    private final String defaultValue;

    /**
     * @param key          key without prefix, or null for rows without a key
     * @param tag          simple element name, e.g. {@code SwitchPreference}
     * @param dependencies keys (without prefix) this node is disabled by: its own
     *                     {@code android:dependency} and those of its enclosing groups
     * @param defaultValue raw {@code android:defaultValue} text, or null
     */
    public PrefNode(String key, String tag, List<String> dependencies, String defaultValue) {
        this.key = key;
        this.tag = tag;
        this.dependencies = dependencies;
        this.defaultValue = defaultValue;
    }

    public String key() {
        return key;
    }

    public String tag() {
        return tag;
    }

    public List<String> dependencies() {
        return dependencies;
    }

    public String defaultValue() {
        return defaultValue;
    }

    public boolean isSwitch() {
        return "SwitchPreference".equals(tag);
    }
}
