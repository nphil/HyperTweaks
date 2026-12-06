package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** The engine / pack seam (LOOK section 11): slot validation, name-map validation, and a second pack through the same engine code. */
public class PackSeamTest {
    private static final SlotList SLOTS = SlotList.ENGINE;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static DesignPack variant(String json) {
        return DesignPack.parse(new StringReader(json));
    }

    /** The material3e pack as JSON with some slots replaced; null removes a slot. */
    private static DesignPack material3eWith(Map<String, String> replaced) throws Exception {
        JsonObject root = JsonParser.parseString(Files.readString(TestTables.LOOK.resolve("packs/material3e/pack.json"))).getAsJsonObject();
        JsonObject slots = root.getAsJsonObject("slots");
        replaced.forEach((slot, value) -> {
            slots.remove(slot);
            if (value != null) {
                slots.add(slot, JsonParser.parseString(value));
            }
        });
        return variant(root.toString());
    }

    private static List<StyleTable> allMaps() throws Exception {
        return List.of(TestTables.nameMap("settings"), TestTables.nameMap("systemui"), TestTables.nameMap("plugin"),
            TestTables.nameMap("home"), TestTables.nameMap("securitycenter"), TestTables.nameMap("intentresolver"));
    }

    @Test
    public void materialPackIsCompleteForTheEngineAndEverySlotHasAName() throws Exception {
        DesignPack pack = TestTables.pack("material3e");
        assertEquals(List.of(), pack.validate(SLOTS, TestTables.framework()));
        assertEquals("every named slot is carried by an entry of this build", List.of(), TableComposer.unnamed(SLOTS, allMaps()));
        for (StyleTable map : allMaps()) {
            assertEquals(List.of(), TableComposer.compose(map, pack, SLOTS, TestTables.framework()));
        }
    }

    @Test
    public void aPackThatLacksOrMistypesASlotIsRejectedWithTheSlotNamed() throws Exception {
        Map<String, String> framework = TestTables.framework();
        Map<String, String> bad = new LinkedHashMap<>();
        bad.put("card.radius.outer", null);                      // missing
        bad.put("row.minHeight", "\"72sp\"");                    // wrong unit
        bad.put("switch.disabled.alpha", "\"opaque\"");          // not a number
        bad.put("accent", "{\"light\":\"system_primary_light\"}"); // no dark role
        bad.put("divider", "{\"light\":\"system_nope_light\",\"dark\":\"system_outline_variant_dark\"}"); // not a framework colour
        bad.put("text.primary", "\"20dp\"");                     // a dimension for a colour
        bad.put("invented.slot", "\"1dp\"");                     // not in the engine's list
        List<String> problems = material3eWith(bad).validate(SLOTS, framework);
        for (String slot : bad.keySet()) {
            assertTrue(slot + " in " + problems, problems.stream().anyMatch(p -> p.contains(slot)));
        }
    }

    @Test
    public void anEntryThatNamesAnUnknownSlotOrTheWrongTypeIsAProblem() throws Exception {
        StyleTable map = TestTables.nameMap("settings");
        map.entries.get(0).slot = "no.such.slot";
        StyleTable other = TestTables.nameMap("settings");
        StyleTable.Entry dimen = other.entries.stream().filter(e -> "dimen".equals(e.type)).findFirst().orElseThrow();
        dimen.slot = "accent";
        StyleTable colour = TestTables.nameMap("settings");
        StyleTable.Entry c = colour.entries.stream().filter(e -> "color".equals(e.type)).findFirst().orElseThrow();
        c.slot = "row.minHeight";
        DesignPack pack = TestTables.pack("material3e");
        assertEquals(1, TableComposer.compose(map, pack, SLOTS, TestTables.framework()).size());
        assertEquals(1, TableComposer.compose(other, pack, SLOTS, TestTables.framework()).size());
        assertEquals(1, TableComposer.compose(colour, pack, SLOTS, TestTables.framework()).size());
    }

    @Test
    public void aSlotWithNoNameOnThisBuildIsReportedNotFatal() throws Exception {
        List<StyleTable> maps = allMaps();
        for (StyleTable m : maps) {
            m.entries.removeIf(e -> "seekbar.track".equals(e.slot) || "cc.margin".equals(e.slot));
        }
        assertEquals(Set.of("seekbar.track", "cc.margin"), new java.util.HashSet<>(TableComposer.unnamed(SLOTS, maps)));
        DesignPack pack = TestTables.pack("material3e");
        for (StyleTable m : maps) {
            assertEquals("the rest still composes", List.of(), TableComposer.compose(m, pack, SLOTS, TestTables.framework()));
        }
    }

    /** A second pack: other radius and row height, two colour roles, and a painter value; same engine code, no engine change. */
    static DesignPack second() throws Exception {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("card.radius.outer", "\"12dp\"");
        m.put("row.minHeight", "\"64dp\"");
        m.put("accent", "{\"light\":\"system_secondary_container_light\",\"dark\":\"system_on_primary_dark\"}");
        m.put("text.primary", "{\"light\":\"system_outline_light\",\"dark\":\"system_outline_dark\"}");
        m.put("search.radius", "\"12dp\"");
        return material3eWith(m);
    }

    @Test
    public void aSecondPackProducesItsOwnTableThroughTheSameComposer() throws Exception {
        Map<String, String> framework = TestTables.framework();
        DesignPack pack = second();
        assertEquals(List.of(), pack.validate(SLOTS, framework));
        StyleTable settings = TestTables.nameMap("settings");
        assertEquals(List.of(), TableComposer.compose(settings, pack, SLOTS, framework));
        int rows = 0;
        int accents = 0;
        int texts = 0;
        for (StyleTable.Entry e : settings.entries) {
            switch (e.slot) {
                case "row.minHeight" -> {
                    assertEquals("64dp", e.ours);
                    rows++;
                }
                case "card.radius.outer" -> assertEquals("12dp", e.ours);
                case "accent" -> {
                    accents++;
                    String light = "system_secondary_container_light";
                    String dark = "system_on_primary_dark";
                    switch (e.mode) {
                        case StyleTable.MODE_BOTH -> {
                            assertEquals(light, e.ref);
                            assertEquals(dark, e.ref_night);
                            assertEquals(framework.get(dark), e.ref_night_id);
                        }
                        case StyleTable.MODE_LIGHT -> assertEquals(light, e.ref);
                        default -> assertEquals(dark, e.ref);
                    }
                    assertEquals(framework.get(e.ref), e.ref_id);
                }
                case "text.primary" -> {
                    texts++;
                    assertTrue(e.ref.startsWith("system_outline_"));
                }
                case "page.margin" -> assertEquals("16dp", e.ours);
                default -> {
                }
            }
        }
        assertEquals(2, rows);
        assertTrue(accents > 0 && texts > 0);

        PackValues pv = PackValues.deliver(pack, SLOTS, framework);
        assertEquals(12f, pv.dp("search.radius"), 0f);
        assertEquals(12f, pv.dp("card.radius.outer"), 0f);
        assertEquals(framework.get("system_secondary_container_light"), "0x" + String.format("%08x", pv.colorId("accent", false)));
        assertEquals((int) Long.parseLong(framework.get("system_on_primary_dark").substring(2), 16), pv.colorId("accent", true));
    }

    @Test
    public void theSecondPackBuildsTheSameKindOfBundleAsMaterial() throws Exception {
        Path apk = tmp.newFile().toPath();
        Files.writeString(apk, "settings apk bytes");
        Map<String, String> framework = TestTables.framework();
        Set<String> colors = Set.of(StyleTable.LAYER_COLORS, StyleTable.LAYER_SHAPES);
        byte[][] arsc = new byte[2][];
        int n = 0;
        for (DesignPack pack : List.of(TestTables.pack("material3e"), second())) {
            StyleTable t = TestTables.nameMap("settings");
            assertEquals(List.of(), TableComposer.compose(t, pack, SLOTS, framework));
            StyleTable.Apk a = new StyleTable.Apk();
            a.path = "/system_ext/priv-app/Settings/Settings.apk";
            a.size = Files.size(apk);
            a.sha256 = LookGate.sha256(apk);
            t.apks = new ArrayList<>(List.of(a));
            PackValues pv = PackValues.deliver(pack, SLOTS, framework);
            String json = LookGate.prepare(t, colors, null, path -> apk, List.of(a.path), 1L, pack.id, pv);
            LookGate.Prepared p = LookGate.parse(json);
            assertNotNull(p);
            assertEquals(pack.id, p.pack);
            assertEquals(pv.toMap(), p.painterValues);
            arsc[n++] = p.arsc;
        }
        assertFalse("another pack gives another table", java.util.Arrays.equals(arsc[0], arsc[1]));
    }

    @Test
    public void aBundleWithoutAPackParsesWithoutOne() throws Exception {
        Path apk = tmp.newFile().toPath();
        Files.writeString(apk, "settings apk bytes");
        StyleTable t = TestTables.settings();
        StyleTable.Apk a = new StyleTable.Apk();
        a.path = "/system_ext/priv-app/Settings/Settings.apk";
        a.size = Files.size(apk);
        a.sha256 = LookGate.sha256(apk);
        t.apks = new ArrayList<>(List.of(a));
        LookGate.Prepared p = LookGate.parse(LookGate.prepare(t, Set.of(StyleTable.LAYER_COLORS), path -> apk, List.of(a.path), 1L));
        assertNotNull(p);
        assertNull(p.pack);
        assertTrue(p.painterValues.isEmpty());
    }

    /** What a trivial painter set reads: one dimension in two units' worth of dp, one colour per role. */
    private record Trivial(float radiusPx, int accentLight, int accentDark) {
    }

    @Test
    public void painterValuesReachAPainterSetAndAnUnbuildablePackIsRefused() throws Exception {
        Map<String, String> framework = TestTables.framework();
        PackRegistry<Trivial> registry = new PackRegistry<Trivial>()
            .add("second", v -> new Trivial(v.dp("search.radius") * 2f, v.colorId("accent", false), v.colorId("accent", true)))
            .add("broken", v -> new Trivial(v.dp("search.radius"), v.colorId("not.a.slot", false), 0));
        PackValues pv = PackValues.deliver(second(), SLOTS, framework);
        Trivial t = registry.create("second", pv);
        assertEquals(24f, t.radiusPx(), 0f);
        assertEquals(pv.colorId("accent", false), t.accentLight());
        assertNull("a slot the values do not have", registry.create("broken", pv));
        assertNull("a pack this build has no painters for", registry.create("glass", pv));
        assertNull("values of the wrong unit", new PackRegistry<Trivial>().add("x", v -> new Trivial(v.sp("search.radius"), 0, 0)).create("x", pv));
        PackValues roundTrip = PackValues.of(pv.toMap());
        assertEquals(pv.toMap(), roundTrip.toMap());
        assertEquals(pv.dp("cc.tile.corner"), roundTrip.dp("cc.tile.corner"), 0f);
    }

    @Test
    public void expectationsComeFromThePackAndResolveSlotReferences() throws Exception {
        DesignPack material = TestTables.pack("material3e");
        Map<String, Object> e = material.resolvedExpect(SLOTS);
        assertEquals(72.0, (double) e.get("row"), 0);
        assertEquals(20.0, (double) e.get("radius"), 0);
        assertEquals(36.4, (double) e.get("cc.blur.collapsed"), 1e-9);
        assertEquals(4.0, (double) e.get("margin_delta"), 0);
        assertEquals("flex", e.get("family"));
        assertEquals("the Control Center glyph sits at padStart + size / 2", 16.0 + 24.0 / 2, (double) e.get("cc.glyph.centre.x"), 0);
        assertEquals("the Control Center glyph sits at half the tile height", 72.0 / 2, (double) e.get("cc.glyph.centre.y"), 0);
        assertEquals(64.0, (double) second().resolvedExpect(SLOTS).get("row"), 0);
    }

    @Test
    public void otherLookModulesAreFoundByScope() {
        String enabled = "com.example.glass   10284 enable\ncom.example.fonts 10300 enable\nnet.nateshome.hypertweaks 10001 enable\n";
        Map<String, String> scopes = Map.of(
            "com.example.glass", "com.example.glass/0\ncom.android.systemui/0\n",
            "com.example.fonts", "com.example.fonts/0\ncom.android.chrome/0\n",
            "net.nateshome.hypertweaks", "com.android.settings/0\n");
        assertEquals(List.of("com.example.glass"), LookOtherModules.conflicts(enabled, scopes::get, "net.nateshome.hypertweaks"));
        assertEquals(List.of(), LookOtherModules.conflicts("ERROR: transact failed\n", scopes::get, "x"));
        assertEquals(List.of(), LookOtherModules.conflicts(null, scopes::get, "x"));
        assertEquals(List.of("com.example.glass"), LookOtherModules.conflicts("com.example.glass 1 enable", p -> "com.android.settings/0", "x"));
    }
}
