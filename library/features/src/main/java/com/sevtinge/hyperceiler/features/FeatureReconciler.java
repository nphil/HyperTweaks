package com.sevtinge.hyperceiler.features;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Makes the store agree with what the user can see: every hidden feature is off.
 *
 * <p>Hooks read the store, not the UI, so a hidden feature whose key is still on would keep
 * running. A boolean key whose hook-side default is ON while the key is absent is written as an
 * explicit {@code false}; removing it would turn the feature on. Values that are displaced are
 * parked in {@link DisplacedValues} and put back when the feature is visible again.
 */
public final class FeatureReconciler {
    private FeatureReconciler() {
    }

    public static final class Result {
        private final List<String> forcedOff = new ArrayList<>();
        private final List<String> restored = new ArrayList<>();

        /** Keys that were switched off or removed. */
        public List<String> forcedOff() {
            return Collections.unmodifiableList(forcedOff);
        }

        /** Keys whose earlier value was put back. */
        public List<String> restored() {
            return Collections.unmodifiableList(restored);
        }
    }

    public static Result reconcile(FeatureVisibility visibility, HookKeyIndex hooks,
                                   PrefStore store, DisplacedValues displaced) {
        FeatureRegistry registry = visibility.registry();
        Set<String> hidden = new TreeSet<>();
        Set<String> shown = new TreeSet<>();
        for (Feature f : registry.features()) {
            if (f.isAppSurface()) {
                continue;
            }
            // A feature outside its OS range is treated like a hidden one: it is not usable here.
            Set<String> target = visibility.stateOf(f) == FeatureVisibility.State.VISIBLE ? shown : hidden;
            target.addAll(f.keys());
        }
        // Keys the hooks read that no feature lists are not allowed either.
        Set<String> listed = registry.allKeys();
        for (Set<String> read : List.of(hooks.booleans(), hooks.other())) {
            for (String key : read) {
                if (!listed.contains(key) && !InfraKeys.isInfra(key)) {
                    hidden.add(key);
                }
            }
        }

        Result result = new Result();
        for (String key : hidden) {
            if (forceOff(key, hooks, store, displaced)) {
                result.forcedOff.add(key);
            }
        }
        for (String key : shown) {
            if (restore(key, store, displaced)) {
                result.restored.add(key);
            }
        }
        return result;
    }

    private static boolean forceOff(String key, HookKeyIndex hooks, PrefStore store, DisplacedValues displaced) {
        Object current = store.get(key);
        if (current == null) {
            if (!hooks.isDefaultOn(key)) {
                return false;
            }
            displaced.put(key, Boolean.TRUE);
            store.put(key, Boolean.FALSE);
            return true;
        }
        if (current instanceof Boolean) {
            if (!(Boolean) current) {
                return false;
            }
            displaced.put(key, Boolean.TRUE);
            store.put(key, Boolean.FALSE);
            return true;
        }
        displaced.put(key, current);
        if (hooks.isDefaultOn(key)) {
            store.put(key, Boolean.FALSE);
        } else {
            store.remove(key);
        }
        return true;
    }

    private static boolean restore(String key, PrefStore store, DisplacedValues displaced) {
        Object saved = displaced.get(key);
        if (saved == null) {
            return false;
        }
        Object current = store.get(key);
        boolean atOffState = Boolean.FALSE.equals(current) || (current == null && !(saved instanceof Boolean));
        if (atOffState) {
            store.put(key, saved);
        }
        displaced.remove(key);
        return atOffState;
    }
}
