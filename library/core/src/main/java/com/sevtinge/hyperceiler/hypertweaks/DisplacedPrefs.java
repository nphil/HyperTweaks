package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.content.SharedPreferences;

import com.sevtinge.hyperceiler.features.DisplacedValues;

import java.util.HashSet;
import java.util.Set;

/**
 * Values the reconciler displaced, in a private preferences file that only the app process reads
 * and writes (the hooks never see it).
 */
final class DisplacedPrefs implements DisplacedValues {
    private final SharedPreferences prefs;

    DisplacedPrefs(Context context) {
        prefs = context.getSharedPreferences("hypertweaks_displaced", Context.MODE_PRIVATE);
    }

    @Override
    public Object get(String key) {
        return prefs.getAll().get(key);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void put(String key, Object value) {
        SharedPreferences.Editor editor = prefs.edit();
        if (value instanceof Boolean b) {
            editor.putBoolean(key, b);
        } else if (value instanceof Integer i) {
            editor.putInt(key, i);
        } else if (value instanceof Long l) {
            editor.putLong(key, l);
        } else if (value instanceof Float f) {
            editor.putFloat(key, f);
        } else if (value instanceof String s) {
            editor.putString(key, s);
        } else if (value instanceof Set<?> set) {
            editor.putStringSet(key, new HashSet<>((Set<String>) set));
        } else {
            throw new IllegalArgumentException("Unsupported preference value for " + key + ": " + value);
        }
        editor.commit();
    }

    @Override
    public void remove(String key) {
        prefs.edit().remove(key).commit();
    }
}
