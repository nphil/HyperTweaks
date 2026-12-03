package com.sevtinge.hyperceiler.hypertweaks;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.FeatureRegistry;
import com.sevtinge.hyperceiler.features.PrefStore;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** The module's preferences, seen by the reconciler without the {@code prefs_key_} prefix. */
final class PrefsBridgeStore implements PrefStore {
    private static final String PREFIX = FeatureRegistry.KEY_PREFIX;

    @Override
    public Set<String> keys() {
        Set<String> keys = new HashSet<>();
        for (String raw : PrefsBridge.getAll().keySet()) {
            if (raw.startsWith(PREFIX)) {
                keys.add(raw.substring(PREFIX.length()));
            }
        }
        return keys;
    }

    @Override
    public Object get(String key) {
        Map<String, ?> all = PrefsBridge.getAll();
        return all.get(PREFIX + key);
    }

    @Override
    public void put(String key, Object value) {
        PrefsBridge.putByApp(PREFIX + key, value);
    }

    @Override
    public void remove(String key) {
        PrefsBridge.removeByApp(PREFIX + key);
    }
}
