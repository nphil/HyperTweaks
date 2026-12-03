package com.sevtinge.hyperceiler.features;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** In-memory store that doubles as the displaced-value stash. */
final class FakeStore implements PrefStore, DisplacedValues {
    final Map<String, Object> values = new TreeMap<>();

    @Override
    public Set<String> keys() {
        return values.keySet();
    }

    @Override
    public Object get(String key) {
        return values.get(key);
    }

    @Override
    public void put(String key, Object value) {
        values.put(key, value);
    }

    @Override
    public void remove(String key) {
        values.remove(key);
    }
}
