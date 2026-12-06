package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class ArscWriterTest {
    /** (type id, entry index, config hex) -> {data type, data}, plus the package header, read back from the bytes. */
    private static final class Parsed {
        String pkgName;
        int pkgId;
        List<String> keyNames;
        final Map<String, int[]> values = new HashMap<>();
        final Map<Integer, Integer> specCounts = new HashMap<>();
    }

    private static Parsed parse(byte[] arsc) {
        ByteBuffer b = ByteBuffer.wrap(arsc).order(ByteOrder.LITTLE_ENDIAN);
        Parsed p = new Parsed();
        assertEquals(0x0002, b.getShort(0));
        assertEquals(arsc.length, b.getInt(4));
        int off = b.getShort(2);
        // global string pool, then the package
        off += b.getInt(off + 4);
        assertEquals(0x0200, b.getShort(off));
        int pkgSize = b.getInt(off + 4);
        p.pkgId = b.getInt(off + 8);
        byte[] name = new byte[256];
        b.position(off + 12);
        b.get(name);
        p.pkgName = new String(name, StandardCharsets.UTF_16LE).split("\0")[0];
        int typeStrings = b.getInt(off + 268);
        int keyStrings = b.getInt(off + 276);
        p.keyNames = pool(b, off + keyStrings);
        int pos = off + b.getShort(off + 2);
        int end = off + pkgSize;
        while (pos < end) {
            int type = b.getShort(pos) & 0xFFFF;
            int hsz = b.getShort(pos + 2) & 0xFFFF;
            int size = b.getInt(pos + 4);
            if (type == 0x0202) {
                p.specCounts.put(b.get(pos + 8) & 0xFF, b.getInt(pos + 12));
            } else if (type == 0x0201) {
                int tid = b.get(pos + 8) & 0xFF;
                int ecount = b.getInt(pos + 12);
                int estart = b.getInt(pos + 16);
                StringBuilder cfg = new StringBuilder();
                for (int i = pos + 20; i < pos + hsz; i++) {
                    cfg.append(String.format("%02x", b.get(i)));
                }
                for (int i = 0; i < ecount; i++) {
                    int o = b.getInt(pos + hsz + 4 * i);
                    if (o == 0xFFFFFFFF) {
                        continue;
                    }
                    int q = pos + estart + o;
                    int dtype = b.get(q + 11) & 0xFF;
                    int data = b.getInt(q + 12);
                    int key = b.getInt(q + 4);
                    p.values.put(tid + ":" + i + ":" + cfg, new int[]{dtype, data, key});
                }
            }
            pos += size;
        }
        return p;
    }

    private static List<String> pool(ByteBuffer b, int off) {
        int count = b.getInt(off + 8);
        int start = b.getInt(off + 20);
        List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            int p = off + start + b.getInt(off + 28 + 4 * i);
            int n = b.get(p) & 0xFF;
            p += (n & 0x80) != 0 ? 2 : 1;
            int len = b.get(p) & 0xFF;
            p += 1;
            byte[] s = new byte[len];
            for (int k = 0; k < len; k++) {
                s[k] = b.get(p + k);
            }
            out.add(new String(s, StandardCharsets.UTF_8));
        }
        return out;
    }

    @Test
    public void roundTripKeepsIdsConfigurationsAndValues() throws Exception {
        StyleTable t = TestTables.settings();
        byte[] arsc = ArscWriter.build(t, Set.of(StyleTable.LAYER_COLORS, StyleTable.LAYER_SHAPES, StyleTable.LAYER_TYPE));
        assertNotNull(arsc);
        Parsed p = parse(arsc);
        assertEquals("com.android.settings", p.pkgName);
        assertEquals(0x7f, p.pkgId);
        int checked = 0;
        for (StyleTable.Entry e : t.entries) {
            int tid = (e.idValue() >> 16) & 0xFF;
            int idx = e.idValue() & 0xFFFF;
            assertEquals(t.layout.types.get(Integer.toString(tid)).entries, (int) p.specCounts.get(tid));
            for (StyleTable.Config c : e.configs) {
                int[] v = p.values.get(tid + ":" + idx + ":" + c.config);
                assertNotNull(e.name + " under its stock configuration", v);
                assertEquals(e.name, p.keyNames.get(v[2]));
                if ("color".equals(e.type)) {
                    assertEquals(0x01, v[0]);
                    boolean night = ArscWriter.isNight(ArscWriter.hex(c.config)) && e.ref_night_id != null;
                    assertEquals(Long.parseLong((night ? e.ref_night_id : e.ref_id).substring(2), 16), v[1] & 0xFFFFFFFFL);
                } else if (e.isFloat()) {
                    assertEquals(0x04, v[0]);
                    assertEquals(Float.floatToIntBits(Float.parseFloat(e.ours)), v[1]);
                } else if ("integer".equals(e.type)) {
                    assertEquals(0x10, v[0]);
                    assertEquals(Integer.parseInt(e.ours), v[1]);
                } else {
                    assertEquals(0x05, v[0]);
                    assertEquals(ArscWriter.dimension(e.ours), v[1]);
                }
                checked++;
            }
        }
        assertEquals(checked, p.values.size());
        assertTrue(checked >= 30);
    }

    @Test
    public void onlyTheEnabledLayersAreWritten() throws Exception {
        StyleTable t = TestTables.settings();
        byte[] arsc = ArscWriter.build(t, Set.of(StyleTable.LAYER_COLORS));
        Parsed p = parse(arsc);
        int colors = 0;
        for (StyleTable.Entry e : t.entries) {
            colors += "colors".equals(e.layer) ? e.configs.size() : 0;
        }
        assertEquals(colors, p.values.size());
        for (int[] v : p.values.values()) {
            assertEquals(0x01, v[0]);
        }
        assertNull(ArscWriter.build(t, Set.of()));
    }

    @Test
    public void onlyTheSwitchedOnSurfacesAreWritten() throws Exception {
        StyleTable t = TestTables.settings();
        StyleTable.Entry moved = t.entries.get(0);
        moved.surface = "shade";
        Set<String> all = Set.of(StyleTable.LAYER_COLORS, StyleTable.LAYER_SHAPES, StyleTable.LAYER_TYPE);
        int withShade = parse(ArscWriter.build(t, all, Set.of("settings", "shade"))).values.size();
        int withoutShade = parse(ArscWriter.build(t, all, Set.of("settings"))).values.size();
        assertEquals(moved.configs.size(), withShade - withoutShade);
        assertNull(ArscWriter.build(t, all, Set.of("cc")));
        // No surface list: everything, as before surfaces existed.
        assertEquals(parse(ArscWriter.build(t, all, Set.of("settings", "shade", "panes"))).values.size(), parse(ArscWriter.build(t, all)).values.size());
    }

    @Test
    public void shadeEntriesAreWrittenForTheirSurfaceOnlyWithBlendModesAsIntegers() throws Exception {
        StyleTable t = TestTables.systemui();
        Set<String> colorsAndShapes = Set.of(StyleTable.LAYER_COLORS, StyleTable.LAYER_SHAPES);
        assertNull(ArscWriter.build(t, colorsAndShapes, Set.of("cc")));
        Parsed p = parse(ArscWriter.build(t, colorsAndShapes, Set.of("shade")));
        int ints = 0;
        for (StyleTable.Entry e : t.entries) {
            if (!"shade".equals(e.surface)) {
                // A dialogs entry is not written while only the shade is on.
                assertNull(e.name, p.values.get(((e.idValue() >> 16) & 0xFF) + ":" + (e.idValue() & 0xFFFF) + ":" + e.configs.get(0).config));
                continue;
            }
            if (!"integer".equals(e.type)) {
                continue;
            }
            int tid = (e.idValue() >> 16) & 0xFF;
            int idx = e.idValue() & 0xFFFF;
            for (StyleTable.Config c : e.configs) {
                int[] v = p.values.get(tid + ":" + idx + ":" + c.config);
                assertNotNull(e.name, v);
                assertEquals(e.name, 0x10, v[0]);
                assertEquals(e.name, Integer.parseInt(e.ours), v[1]);
            }
            ints++;
        }
        assertEquals(4, ints);
        // The type layer has nothing in this table: no font entries.
        assertNull(ArscWriter.build(t, Set.of(StyleTable.LAYER_TYPE), Set.of("shade")));
        // The dialogs surface carries the dialog font sizes in the type layer.
        assertNotNull(ArscWriter.build(t, Set.of(StyleTable.LAYER_TYPE), Set.of("dialogs")));
    }

    @Test
    public void dimensionWords() {
        assertEquals(0x4801, ArscWriter.dimension("72dp"));
        assertEquals(0x1002, ArscWriter.dimension("16sp"));
        // 0.5dp: mantissa 64 in radix 16p7
        assertEquals((64 << 8) | (1 << 4) | 1, ArscWriter.dimension("0.5dp"));
    }

    @Test
    public void nightIsReadFromTheUiModeByte() {
        byte[] day = new byte[64];
        byte[] night = new byte[64];
        night[29] = 0x20;
        assertTrue(ArscWriter.isNight(night));
        assertTrue(!ArscWriter.isNight(day));
    }

    @Test
    public void theSplitRatioIsWrittenAsAFloatAndOnlyWithThePanesSurface() throws Exception {
        StyleTable t = TestTables.settings();
        StyleTable.Entry ratio = null;
        for (StyleTable.Entry e : t.entries) {
            if ("config_activity_embed_split_ratio".equals(e.name)) {
                ratio = e;
            }
        }
        assertNotNull(ratio);
        assertTrue(ratio.isFloat());
        Set<String> shapes = Set.of(StyleTable.LAYER_SHAPES);
        String key = ((ratio.idValue() >> 16) & 0xFF) + ":" + (ratio.idValue() & 0xFFFF) + ":" + ratio.configs.get(0).config;
        assertNull(parse(ArscWriter.build(t, shapes, Set.of("settings"))).values.get(key));
        int[] v = parse(ArscWriter.build(t, shapes, Set.of("panes"))).values.get(key);
        assertNotNull(v);
        assertEquals(0x04, v[0]);
        assertEquals(0.3636f, Float.intBitsToFloat(v[1]), 0f);
    }
}
