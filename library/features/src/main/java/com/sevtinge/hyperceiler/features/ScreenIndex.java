package com.sevtinge.hyperceiler.features;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The keyed rows of one upstream preference screen, in document order. */
public final class ScreenIndex {
    private final Map<String, PrefNode> byKey = new LinkedHashMap<>();
    private final List<PrefNode> nodes;

    public ScreenIndex(List<PrefNode> nodes) {
        this.nodes = nodes;
        for (PrefNode n : nodes) {
            if (n.key() != null) {
                byKey.put(n.key(), n);
            }
        }
    }

    public List<PrefNode> nodes() {
        return nodes;
    }

    /** The row with this key, or null when the screen has none. */
    public PrefNode find(String key) {
        return byKey.get(key);
    }

    /** Keyed rows that {@code key} disables, directly or through an enclosing group. */
    public List<PrefNode> dependantsOf(String key) {
        List<PrefNode> out = new ArrayList<>();
        for (PrefNode n : nodes) {
            if (n.key() != null && n.dependencies().contains(key)) {
                out.add(n);
            }
        }
        return out;
    }
}
