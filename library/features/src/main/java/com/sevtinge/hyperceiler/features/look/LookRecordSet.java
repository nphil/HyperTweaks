package com.sevtinge.hyperceiler.features.look;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The verified records of one host process as the app stores them and the process reads them (LOOK section 11).
 *
 * <p>All tables of a process (SystemUI: itself and the plugin) are written as ONE value, so a process that starts while the app is
 * verifying reads either the whole earlier set or the whole new one, never one table of each. The set names the design pack, and every
 * table in it repeats the pack id, the pack's painter values and a revision of what the tables were composed from (pack file, framework
 * colours and name maps); {@link #select} refuses the set unless all of that agrees and the set holds exactly the process's tables and
 * the pack the user chose. That check runs before anything is attached.
 *
 * <p>Records stored by earlier versions (one per table, no pack) are accepted as pack {@value #LEGACY_PACK} until the app has replaced
 * them with a set: they were composed from the very values that pack has, and every other check of the gate still runs on them.
 */
public final class LookRecordSet {
    /** The pack the records written before packs belong to. */
    public static final String LEGACY_PACK = "material3e";

    private LookRecordSet() {
    }

    /** What the process reads: the bundles in the order of its tables and the pack and painter values they agree on, or the reason for nothing. */
    public record Selection(String reason, String pack, Map<String, String> painterValues, List<LookGate.Prepared> prepared, boolean legacy) {
        public boolean ok() {
            return reason == null;
        }

        static Selection refused(String reason) {
            return new Selection(reason, null, Map.of(), List.of(), false);
        }
    }

    /**
     * The set value the app stores: the pack, the revision and every table's bundle (as made by {@link LookGate#prepare}), keyed by the
     * table's short name ({@link LookSwitches.Target#table()}).
     */
    public static String encode(String pack, String gen, Map<String, String> bundlesByTable) {
        JsonObject root = new JsonObject();
        root.addProperty("pack", pack);
        root.addProperty("gen", gen);
        JsonObject bundles = new JsonObject();
        bundlesByTable.forEach((table, json) -> bundles.add(table, JsonParser.parseString(json)));
        root.add("bundles", bundles);
        return root.toString();
    }

    /**
     * Reads what a process needs from the stored values.
     *
     * @param setJson      the value stored under {@link LookSwitches#setKey}, or empty
     * @param legacyRecord the value stored under {@link LookSwitches#recordKey} of a table, as an earlier version wrote it
     * @param tables       the short names of the tables the process needs, in order
     * @param chosenPack   the pack the user chose
     */
    public static Selection select(String setJson, Function<String, String> legacyRecord, List<String> tables, String chosenPack) {
        if (tables.isEmpty()) {
            return Selection.refused(LookGate.REASON_NO_RECORD);
        }
        List<LookGate.Prepared> found = new ArrayList<>();
        String pack;
        Map<String, String> values;
        boolean legacy = setJson == null || setJson.isEmpty();
        if (legacy) {
            for (String t : tables) {
                LookGate.Prepared p = LookGate.parse(legacyRecord.apply(t));
                // A record of the new kind outside a set is not trusted: it cannot be told apart from half of a write.
                if (p == null || p.pack != null || p.gen != null) {
                    return Selection.refused(LookGate.REASON_NO_RECORD);
                }
                found.add(p);
            }
            pack = LEGACY_PACK;
            values = LegacyPackValues.MATERIAL3E;
        } else {
            // One pass over the stored text (org.json, which the bundles are read with anyway): the set is a quarter of a megabyte on the
            // tablet and this runs in the host's start, so it is never parsed twice or turned back into text.
            org.json.JSONObject root;
            org.json.JSONObject bundles;
            try {
                root = new org.json.JSONObject(setJson);
                bundles = root.optJSONObject("bundles");
            } catch (org.json.JSONException damaged) {
                return Selection.refused(LookGate.REASON_NO_RECORD);
            }
            pack = root.has("pack") ? root.optString("pack", null) : null;
            String gen = root.has("gen") ? root.optString("gen", null) : null;
            if (pack == null) {
                return Selection.refused(LookGate.REASON_NO_PACK);
            }
            if (gen == null || bundles == null || bundles.length() != tables.size()) {
                return Selection.refused(LookGate.REASON_NO_RECORD);
            }
            values = null;
            for (String t : tables) {
                org.json.JSONObject one = bundles.optJSONObject(t);
                LookGate.Prepared p = one == null ? null : LookGate.parse(one);
                if (p == null || !pack.equals(p.pack) || !gen.equals(p.gen)) {
                    return Selection.refused(LookGate.REASON_NO_RECORD);
                }
                if (values == null) {
                    values = p.painterValues;
                } else if (!values.equals(p.painterValues)) {
                    return Selection.refused(LookGate.REASON_NO_RECORD);
                }
                found.add(p);
            }
        }
        if (!pack.equals(chosenPack)) {
            return Selection.refused(LookGate.REASON_NO_RECORD);
        }
        return new Selection(null, pack, values, found, legacy);
    }
}
