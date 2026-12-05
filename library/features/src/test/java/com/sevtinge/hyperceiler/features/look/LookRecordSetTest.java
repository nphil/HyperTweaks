package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * How a hooked process picks its records and its painters (LOOK section 11): the record set is read whole, refused unless it agrees with
 * itself and with the pack the user chose, and the pack it names is the one whose painters run. Records written before packs still count.
 */
public class LookRecordSetTest {
    private static final SlotList SLOTS = SlotList.ENGINE;
    private static final Set<String> LAYERS = Set.of(StyleTable.LAYER_COLORS, StyleTable.LAYER_SHAPES);
    private static final Function<String, String> NO_LEGACY = t -> "";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** What a painter set reads from the values of a bundle; the production dispatch below builds one per pack id. */
    private record Painters(String pack, float radiusDp, int accentLight) {
    }

    private PackRegistry<Painters> registry() {
        return new PackRegistry<Painters>()
            .add("material3e", v -> new Painters("material3e", v.dp("card.radius.outer"), v.colorId("accent", false)))
            .add("second", v -> new Painters("second", v.dp("card.radius.outer"), v.colorId("accent", false)));
    }

    /** The stored bundle of one table, composed from the pack with revision {@code gen}. */
    private String bundle(String table, DesignPack pack, String gen) throws Exception {
        Path apk = tmp.newFile().toPath();
        Files.writeString(apk, table + " apk bytes");
        StyleTable t = TestTables.nameMap(table);
        Map<String, String> framework = TestTables.framework();
        assertEquals(List.of(), TableComposer.compose(t, pack, SLOTS, framework));
        StyleTable.Apk a = new StyleTable.Apk();
        a.path = "/system_ext/" + table + ".apk";
        a.size = Files.size(apk);
        a.sha256 = LookGate.sha256(apk);
        t.apks = new ArrayList<>(List.of(a));
        return LookGate.prepare(t, LAYERS, null, path -> apk, List.of(a.path), 1L, pack.id, PackValues.deliver(pack, SLOTS, framework), gen);
    }

    private Map<String, String> bundles(DesignPack pack, String gen, String... tables) throws Exception {
        Map<String, String> out = new LinkedHashMap<>();
        for (String t : tables) {
            out.put(t, bundle(t, pack, gen));
        }
        return out;
    }

    private static String reason(String set, List<String> tables, String chosen) {
        return LookRecordSet.select(set, NO_LEGACY, tables, chosen).reason();
    }

    @Test
    public void theChosenSecondPackReachesItsOwnPainters() throws Exception {
        DesignPack second = PackSeamTest.second();
        second.id = "second";
        String set = LookRecordSet.encode("second", "g1", bundles(second, "g1", "systemui", "plugin"));
        LookRecordSet.Selection sel = LookRecordSet.select(set, NO_LEGACY, List.of("systemui", "plugin"), "second");
        assertTrue(sel.reason(), sel.ok());
        assertFalse(sel.legacy());
        assertEquals(2, sel.prepared().size());
        assertEquals("the bundles come back in the order of the process's tables", "systemui", sel.prepared().get(0).table.substring(sel.prepared().get(0).table.indexOf('-') + 1));

        // The same two calls LookEngine makes: select the records, then build the painters of the pack they name.
        Painters p = registry().create(sel);
        assertNotNull(p);
        assertEquals("the second pack's painters ran, not the first's", "second", p.pack());
        assertEquals(12f, p.radiusDp(), 0f);
        assertEquals(PackValues.deliver(second, SLOTS, TestTables.framework()).colorId("accent", false), p.accentLight());

        // And the first pack still gets its own, from its own records.
        DesignPack first = TestTables.pack("material3e");
        String firstSet = LookRecordSet.encode("material3e", "g2", bundles(first, "g2", "settings"));
        Painters q = registry().create(LookRecordSet.select(firstSet, NO_LEGACY, List.of("settings"), "material3e"));
        assertEquals("material3e", q.pack());
        assertEquals(20f, q.radiusDp(), 0f);
    }

    @Test
    public void aSetForAnotherPackThanTheChosenOneIsStaleAndGivesNoPainters() throws Exception {
        DesignPack second = PackSeamTest.second();
        second.id = "second";
        String set = LookRecordSet.encode("second", "g1", bundles(second, "g1", "settings"));
        LookRecordSet.Selection sel = LookRecordSet.select(set, NO_LEGACY, List.of("settings"), "material3e");
        assertEquals(LookGate.REASON_NO_RECORD, sel.reason());
        assertNull(registry().create(sel));
    }

    @Test
    public void aPackThisBuildHasNoPaintersForGivesNone() throws Exception {
        DesignPack glass = PackSeamTest.second();
        glass.id = "glass";
        String set = LookRecordSet.encode("glass", "g1", bundles(glass, "g1", "settings"));
        LookRecordSet.Selection sel = LookRecordSet.select(set, NO_LEGACY, List.of("settings"), "glass");
        assertTrue(sel.ok());
        assertFalse(registry().has("glass"));
        assertNull(registry().create(sel));
    }

    @Test
    public void everyTableOfTheSetMustAgreeOnPackRevisionAndValues() throws Exception {
        DesignPack first = TestTables.pack("material3e");
        DesignPack second = PackSeamTest.second();
        List<String> tables = List.of("systemui", "plugin");

        // A table from another revision: a start in the middle of a write would have read this under the old scheme.
        Map<String, String> mixedRevision = bundles(first, "g1", "systemui");
        mixedRevision.put("plugin", bundle("plugin", first, "g0"));
        assertEquals(LookGate.REASON_NO_RECORD, reason(LookRecordSet.encode("material3e", "g1", mixedRevision), tables, "material3e"));

        // A table composed from another pack's values.
        Map<String, String> mixedPack = bundles(first, "g1", "systemui");
        mixedPack.put("plugin", bundle("plugin", second, "g1"));
        assertEquals(LookGate.REASON_NO_RECORD, reason(LookRecordSet.encode("material3e", "g1", mixedPack), tables, "material3e"));

        // The same pack id and revision but other painter values.
        DesignPack tweaked = PackSeamTest.second();
        tweaked.id = first.id;
        Map<String, String> mixedValues = bundles(first, "g1", "systemui");
        mixedValues.put("plugin", bundle("plugin", tweaked, "g1"));
        assertEquals(LookGate.REASON_NO_RECORD, reason(LookRecordSet.encode("material3e", "g1", mixedValues), tables, "material3e"));

        // Consistent: accepted.
        assertNull(reason(LookRecordSet.encode("material3e", "g1", bundles(first, "g1", "systemui", "plugin")), tables, "material3e"));
    }

    @Test
    public void theSetMustHoldExactlyTheProcessesTables() throws Exception {
        DesignPack first = TestTables.pack("material3e");
        String both = LookRecordSet.encode("material3e", "g1", bundles(first, "g1", "systemui", "plugin"));
        assertEquals("a table is missing", LookGate.REASON_NO_RECORD, reason(both, List.of("systemui", "plugin", "settings"), "material3e"));
        assertEquals("a table is left over (the plugin's surfaces were switched off since)", LookGate.REASON_NO_RECORD,
            reason(both, List.of("systemui"), "material3e"));
        assertEquals(LookGate.REASON_NO_RECORD, reason(both, List.of(), "material3e"));
    }

    @Test
    public void aDamagedOrPacklessSetIsRefusedWithoutThrowing() throws Exception {
        List<String> tables = List.of("settings");
        assertEquals(LookGate.REASON_NO_RECORD, reason("{not json", tables, "material3e"));
        assertEquals(LookGate.REASON_NO_RECORD, reason("[1,2]", tables, "material3e"));
        assertEquals(LookGate.REASON_NO_PACK, reason("{\"gen\":\"g\",\"bundles\":{}}", tables, "material3e"));
        assertEquals(LookGate.REASON_NO_RECORD, reason("{\"pack\":\"material3e\",\"bundles\":{\"settings\":{}}}", tables, "material3e"));
        assertEquals("nothing stored at all", LookGate.REASON_NO_RECORD, reason("", tables, "material3e"));
    }

    @Test
    public void recordsFromBeforePacksCountAsTheFirstPackUntilTheAppReplacesThem() throws Exception {
        Path apk = tmp.newFile().toPath();
        Files.writeString(apk, "settings apk bytes");
        StyleTable t = TestTables.settings();
        StyleTable.Apk a = new StyleTable.Apk();
        a.path = "/system_ext/settings.apk";
        a.size = Files.size(apk);
        a.sha256 = LookGate.sha256(apk);
        t.apks = new ArrayList<>(List.of(a));
        String old = LookGate.prepare(t, LAYERS, path -> apk, List.of(a.path), 1L);
        Function<String, String> legacy = table -> table.equals("settings") ? old : "";

        LookRecordSet.Selection sel = LookRecordSet.select("", legacy, List.of("settings"), "material3e");
        assertTrue(sel.reason(), sel.ok());
        assertTrue(sel.legacy());
        assertEquals("material3e", sel.pack());
        assertEquals(LookGate.parse(old).arsc.length, sel.prepared().get(0).arsc.length);
        // The painters get the values the first pack had, so a user keeps the look across an update.
        Painters p = registry().create(sel);
        assertEquals("material3e", p.pack());
        assertEquals(20f, p.radiusDp(), 0f);

        assertEquals("a user who chose another pack does not get the old records", LookGate.REASON_NO_RECORD,
            LookRecordSet.select("", legacy, List.of("settings"), "second").reason());
        assertEquals("a table without a record", LookGate.REASON_NO_RECORD,
            LookRecordSet.select("", legacy, List.of("settings", "plugin"), "material3e").reason());
        // The set, once written, wins; the old records are not looked at.
        String set = LookRecordSet.encode("material3e", "g1", bundles(TestTables.pack("material3e"), "g1", "settings"));
        assertFalse(LookRecordSet.select(set, legacy, List.of("settings"), "material3e").legacy());
    }

    @Test
    public void aNewKindOfRecordOutsideASetIsNotTrusted() throws Exception {
        String lone = bundle("settings", TestTables.pack("material3e"), "g1");
        assertEquals(LookGate.REASON_NO_RECORD,
            LookRecordSet.select("", table -> lone, List.of("settings"), "material3e").reason());
    }

    @Test
    public void theLegacyValuesAreEveryPainterSlotOfTheEngineAndReadAsTheirType() {
        PackValues v = PackValues.of(LegacyPackValues.MATERIAL3E);
        int painter = 0;
        for (Slot s : SLOTS.all()) {
            if (!s.painter()) {
                assertFalse(s.name(), LegacyPackValues.MATERIAL3E.containsKey(s.name()));
                continue;
            }
            painter++;
            switch (s.type()) {
                case COLOR -> {
                    v.colorId(s.name(), false);
                    v.colorId(s.name(), true);
                }
                case INT -> v.intValue(s.name());
                default -> {
                    if ("sp".equals(s.unit())) {
                        v.sp(s.name());
                    } else {
                        v.dp(s.name());
                    }
                }
            }
        }
        assertEquals(painter, LegacyPackValues.MATERIAL3E.size());
    }
}
