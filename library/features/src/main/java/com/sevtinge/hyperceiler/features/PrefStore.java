package com.sevtinge.hyperceiler.features;

import java.util.Set;

/** The module's preference store as the reconciler sees it. Keys have no {@code prefs_key_} prefix. */
public interface PrefStore {
    Set<String> keys();

    /** Boolean, Integer, Long, Float, String or Set of String; null when absent. */
    Object get(String key);

    void put(String key, Object value);

    void remove(String key);
}
