package com.sevtinge.hyperceiler.features.look;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The slot values a pack's painters need inside the hooked process (the slots marked {@code painter}). Colours are already resolved to
 * framework resource ids by the app when it verifies, so the process looks nothing up by name. The whole set travels in the verified
 * bundle as text and is read back with the accessors below; a missing or wrongly typed slot throws, and the engine then applies nothing.
 */
public final class PackValues {
    private final Map<String, String> values;

    private PackValues(Map<String, String> values) {
        this.values = values;
    }

    /** Reads the values as they are: the map must not change afterwards (a bundle's, or {@link #toMap()}'s copy). */
    public static PackValues of(Map<String, String> values) {
        return new PackValues(values);
    }

    /** The painter slots of a validated pack, colours as {@code "0xLIGHTID|0xDARKID"}. */
    public static PackValues deliver(DesignPack pack, SlotList list, Map<String, String> framework) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Slot s : list.all()) {
            if (!s.painter()) {
                continue;
            }
            if (s.type() == Slot.Type.COLOR) {
                out.put(s.name(), framework.get(pack.colorName(s.name(), false)) + "|" + framework.get(pack.colorName(s.name(), true)));
            } else {
                out.put(s.name(), pack.text(s.name()));
            }
        }
        return new PackValues(out);
    }

    public Map<String, String> toMap() {
        return new LinkedHashMap<>(values);
    }

    private String get(String slot) {
        String v = values.get(slot);
        if (v == null) {
            throw new IllegalArgumentException("no value for slot " + slot);
        }
        return v;
    }

    /** A dimension in dp. */
    public float dp(String slot) {
        return unit(slot, "dp");
    }

    /** A dimension in sp. */
    public float sp(String slot) {
        return unit(slot, "sp");
    }

    private float unit(String slot, String unit) {
        float f = DesignPack.dimension(get(slot), unit);
        if (Float.isNaN(f)) {
            throw new IllegalArgumentException("slot " + slot + " is not in " + unit);
        }
        return f;
    }

    public int intValue(String slot) {
        return Integer.parseInt(get(slot));
    }

    /** The framework colour resource id of a colour slot for the light or dark role. */
    public int colorId(String slot, boolean night) {
        String[] pair = get(slot).split("\\|");
        if (pair.length != 2) {
            throw new IllegalArgumentException("slot " + slot + " is not a colour");
        }
        String id = pair[night ? 1 : 0];
        if (!id.startsWith("0x")) {
            throw new IllegalArgumentException("slot " + slot + " is not a colour");
        }
        return (int) Long.parseLong(id.substring(2), 16);
    }
}
