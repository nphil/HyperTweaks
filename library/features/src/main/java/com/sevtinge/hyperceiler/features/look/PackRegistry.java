package com.sevtinge.hyperceiler.features.look;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * The packs whose painters this build carries (LOOK section 11): a pack id and the function that builds its painters from the painter
 * values of the verified bundle. {@code P} is the painter set the engine uses (generic here so the engine's code path runs without the
 * Android types).
 */
public final class PackRegistry<P> {
    private final Map<String, Function<PackValues, P>> factories = new LinkedHashMap<>();

    public PackRegistry<P> add(String id, Function<PackValues, P> factory) {
        factories.put(id, factory);
        return this;
    }

    public boolean has(String id) {
        return factories.containsKey(id);
    }

    /** The painters of the pack a record selection names, or null when the selection is refused or this build cannot build them. */
    public P create(LookRecordSet.Selection selection) {
        return selection.ok() ? create(selection.pack(), PackValues.of(selection.painterValues())) : null;
    }

    /**
     * The painters of a pack for these values, or null when this build has no such pack or its painters cannot be built from the values
     * (a slot missing or of the wrong type). The engine then applies nothing.
     */
    public P create(String id, PackValues values) {
        Function<PackValues, P> f = factories.get(id);
        if (f == null) {
            return null;
        }
        try {
            return f.apply(values);
        } catch (RuntimeException badValues) {
            return null;
        }
    }
}
