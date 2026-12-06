package com.sevtinge.hyperceiler.features.look;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A design pack's data (LOOK section 11): a value for each slot of the {@link SlotList}, the reference it was measured against, and the
 * numbers the check scripts expect to find on the device. Read from {@code pack.json}. Colours are given as full framework colour names
 * for the light and the dark role, so a slot can mix roles. The pack's painters (code) live next to this data, never in the engine.
 */
public final class DesignPack {
    public static final String EXPECT_REF = "@";
    private static final Pattern DIMEN = Pattern.compile("(-?\\d+(?:\\.\\d+)?)(dp|sp)");

    public String id;
    public String name;
    public String reference;
    public Map<String, JsonElement> slots = new LinkedHashMap<>();
    /** The pack's vector drawables (B12j): the geometry of glyphs a style table serves as files; the name map says which resources take them. */
    public Map<String, VectorXml.Spec> vectors = new LinkedHashMap<>();
    /** What the checks expect: a number or text as is, or {@code "@slot"} for a slot's value. */
    public Map<String, JsonElement> expect = new LinkedHashMap<>();

    public static DesignPack parse(Reader reader) {
        DesignPack p = new Gson().fromJson(reader, DesignPack.class);
        if (p.slots == null) {
            p.slots = new LinkedHashMap<>();
        }
        if (p.expect == null) {
            p.expect = new LinkedHashMap<>();
        }
        return p;
    }

    /** The text of a dimension or integer slot ({@code "20dp"}, {@code "3"}), or null when the slot is missing or not a plain value. */
    public String text(String slot) {
        JsonElement e = slots.get(slot);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    /** The full framework colour name of a colour slot for the light or dark role, or null. */
    public String colorName(String slot, boolean dark) {
        JsonElement e = slots.get(slot);
        if (e == null || !e.isJsonObject()) {
            return null;
        }
        JsonElement n = ((JsonObject) e).get(dark ? "dark" : "light");
        return n != null && n.isJsonPrimitive() ? n.getAsString() : null;
    }

    /** The number in a dimension such as {@code "20dp"} (the unit must be {@code unit}), or NaN when it is not one. */
    public static float dimension(String text, String unit) {
        if (text == null) {
            return Float.NaN;
        }
        Matcher m = DIMEN.matcher(text);
        return m.matches() && m.group(2).equals(unit) ? Float.parseFloat(m.group(1)) : Float.NaN;
    }

    /**
     * Problems that make the pack unusable with this engine: a value missing, one the slot's type does not allow, a slot the engine does
     * not know, a colour name that is not a framework colour. Empty means complete.
     */
    public List<String> validate(SlotList list, Map<String, String> framework) {
        List<String> problems = new ArrayList<>();
        for (String name : slots.keySet()) {
            if (list.find(name) == null) {
                problems.add("pack " + id + ": unknown slot " + name);
            }
        }
        for (Slot s : list.all()) {
            JsonElement e = slots.get(s.name());
            if (e == null) {
                problems.add("pack " + id + ": no value for slot " + s.name());
                continue;
            }
            switch (s.type()) {
                case COLOR -> {
                    for (boolean dark : new boolean[]{false, true}) {
                        String c = colorName(s.name(), dark);
                        if (c == null) {
                            problems.add("pack " + id + ": slot " + s.name() + " needs a " + (dark ? "dark" : "light") + " colour");
                        } else if (!framework.containsKey(c)) {
                            problems.add("pack " + id + ": slot " + s.name() + " names " + c + ", which is not a framework colour");
                        }
                    }
                }
                case DIMEN -> {
                    if (Float.isNaN(dimension(text(s.name()), s.unit()))) {
                        problems.add("pack " + id + ": slot " + s.name() + " needs a number in " + s.unit() + ", has " + e);
                    }
                }
                case INT -> {
                    String t = text(s.name());
                    if (t == null || !t.matches("-?\\d+")) {
                        problems.add("pack " + id + ": slot " + s.name() + " needs a whole number, has " + e);
                    }
                }
                case DECIMAL -> {
                    String t = text(s.name());
                    if (t == null || !t.matches("\\d+(\\.\\d+)?")) {
                        problems.add("pack " + id + ": slot " + s.name() + " needs a decimal number, has " + e);
                    }
                }
            }
        }
        return problems;
    }

    /**
     * The expectations as plain values for the check scripts: numbers for dimensions and integers (the unit dropped), the text of anything
     * else. A {@code "@slot"} reference that cannot be resolved is left out.
     */
    public Map<String, Object> resolvedExpect(SlotList list) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : expect.entrySet()) {
            JsonElement v = e.getValue();
            if (!v.isJsonPrimitive()) {
                continue;
            }
            JsonPrimitive p = v.getAsJsonPrimitive();
            if (p.isNumber()) {
                out.put(e.getKey(), p.getAsDouble());
            } else if (p.getAsString().startsWith(EXPECT_REF)) {
                Slot s = list.find(p.getAsString().substring(1));
                String t = s == null ? null : text(s.name());
                if (t == null) {
                    continue;
                }
                Matcher m = DIMEN.matcher(t);
                out.put(e.getKey(), m.matches() ? (Object) Double.parseDouble(m.group(1)) : t.matches("-?\\d+") ? (Object) Double.parseDouble(t) : t);
            } else {
                out.put(e.getKey(), p.getAsString());
            }
        }
        return out;
    }
}
