package com.sevtinge.hyperceiler.features.look;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds a style table from a per-build name map and a design pack (LOOK section 11): the name map says which of Xiaomi's resources
 * carry which slot, the pack says what the slot's value is. The result is the table {@link ArscWriter} and {@link LookGate} take. No
 * design value is read from anywhere else.
 */
public final class TableComposer {
    private TableComposer() {
    }

    /** The framework colour ids of a build ({@code {"colors": {"system_primary_light": "0x01060060", ...}}}). */
    public static Map<String, String> parseFramework(Reader reader) {
        JsonObject colors = new Gson().fromJson(reader, JsonObject.class).getAsJsonObject("colors");
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, com.google.gson.JsonElement> e : colors.entrySet()) {
            out.put(e.getKey(), e.getValue().getAsString());
        }
        return out;
    }

    /**
     * Fills every entry of the name map with the pack's value for its slot, in place. Returns the problems found (an entry naming a slot
     * the engine does not have, a slot of another type, a mode the colour does not allow, a value the pack lacks); the table must not be
     * used when there are any.
     */
    public static List<String> compose(StyleTable nameMap, DesignPack pack, SlotList list, Map<String, String> framework) {
        List<String> problems = new ArrayList<>();
        for (StyleTable.Entry e : nameMap.entries) {
            if (e.isVector()) {
                composeVector(nameMap, e, pack, problems);
                continue;
            }
            Slot slot = e.slot == null ? null : list.find(e.slot);
            if (slot == null) {
                problems.add(nameMap.table_id + ": " + e.name + " names unknown slot " + e.slot);
                continue;
            }
            switch (slot.type()) {
                case COLOR -> composeColor(nameMap, e, slot, pack, framework, problems);
                case DIMEN -> {
                    String t = "dimen".equals(e.type) ? pack.text(slot.name()) : null;
                    if (t == null || Float.isNaN(DesignPack.dimension(t, slot.unit()))) {
                        problems.add(nameMap.table_id + ": " + e.name + " (" + e.type + ") cannot take slot " + slot.name());
                    } else {
                        e.ours = t;
                    }
                }
                case INT -> {
                    String t = "integer".equals(e.type) ? pack.text(slot.name()) : null;
                    if (t == null || !t.matches("-?\\d+")) {
                        problems.add(nameMap.table_id + ": " + e.name + " (" + e.type + ") cannot take slot " + slot.name());
                    } else {
                        e.ours = t;
                    }
                }
                case DECIMAL -> {
                    String t = e.isFloat() ? pack.text(slot.name()) : null;
                    if (t == null || !t.matches("\\d+(\\.\\d+)?")) {
                        problems.add(nameMap.table_id + ": " + e.name + " (" + e.type + ") cannot take slot " + slot.name());
                    } else {
                        e.ours = t;
                    }
                }
            }
        }
        return problems;
    }

    /** A file-backed entry: the pack's vector with the entry's fill, as binary XML at a path of its own. */
    private static void composeVector(StyleTable table, StyleTable.Entry e, DesignPack pack, List<String> problems) {
        VectorXml.Spec spec = pack.vectors.get(e.vector);
        if (!"drawable".equals(e.type) || spec == null || spec.paths.isEmpty() || !VectorXml.validFill(e.fill)) {
            problems.add(table.table_id + ": " + e.name + " (" + e.type + ") cannot take vector " + e.vector);
            return;
        }
        for (VectorXml.PathSpec p : spec.paths) {
            if (p.d == null || p.d.isEmpty()) {
                problems.add(table.table_id + ": vector " + e.vector + " has an empty path");
                return;
            }
        }
        e.file = "res/drawable/ht_" + e.name + ".xml";
        e.xml = VectorXml.build(spec, e.fill);
    }

    private static void composeColor(StyleTable table, StyleTable.Entry e, Slot slot, DesignPack pack, Map<String, String> framework,
                                     List<String> problems) {
        if (!"color".equals(e.type) || e.mode == null) {
            problems.add(table.table_id + ": " + e.name + " (" + e.type + ", mode " + e.mode + ") cannot take colour slot " + slot.name());
            return;
        }
        String light = pack.colorName(slot.name(), false);
        String dark = pack.colorName(slot.name(), true);
        switch (e.mode) {
            case StyleTable.MODE_BOTH -> {
                set(table, e, light, framework, false, problems);
                set(table, e, dark, framework, true, problems);
            }
            case StyleTable.MODE_LIGHT -> set(table, e, light, framework, false, problems);
            case StyleTable.MODE_DARK -> set(table, e, dark, framework, false, problems);
            default -> problems.add(table.table_id + ": " + e.name + " has unknown mode " + e.mode);
        }
    }

    private static void set(StyleTable table, StyleTable.Entry e, String name, Map<String, String> framework, boolean night,
                            List<String> problems) {
        String id = name == null ? null : framework.get(name);
        if (id == null) {
            problems.add(table.table_id + ": " + e.name + " needs colour " + name + ", which is not a framework colour");
            return;
        }
        if (night) {
            e.ref_night = name;
            e.ref_night_id = id;
        } else {
            e.ref = name;
            e.ref_id = id;
        }
    }

    /**
     * Named slots that no entry of any of these name maps carries: the build has no resource for them, so they cannot be themed here. That
     * is reported, not fatal; the rest of the look still applies.
     */
    public static List<String> unnamed(SlotList list, Collection<StyleTable> nameMaps) {
        Set<String> used = new HashSet<>();
        for (StyleTable t : nameMaps) {
            for (StyleTable.Entry e : t.entries) {
                used.add(e.slot);
            }
        }
        List<String> out = new ArrayList<>();
        for (Slot s : list.all()) {
            if (s.named() && !used.contains(s.name())) {
                out.add(s.name());
            }
        }
        return out;
    }
}
