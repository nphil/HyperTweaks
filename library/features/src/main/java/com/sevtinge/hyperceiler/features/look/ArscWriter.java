package com.sevtinge.hyperceiler.features.look;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Builds a resources.arsc holding only the entries of a style table (LOOK section 6): the same package
 * name and id, the same resource ids and names, and for each entry one value under every configuration the
 * app itself defines for that name, so our value wins the tie and survives rotation and dark mode. The
 * bytes are what {@code ResourcesProvider.loadFromTable} reads. Pure Java: the same code runs on the
 * server for the tests and inside the hooked process.
 */
public final class ArscWriter {
    private static final int NO_ENTRY = 0xFFFFFFFF;
    private static final int T_REF = 0x01;
    private static final int T_STRING = 0x03;
    private static final int T_DIM = 0x05;
    private static final int T_FLOAT = 0x04;
    private static final int T_INT_DEC = 0x10;
    private static final int UNIT_DP = 1;
    private static final int UNIT_SP = 2;
    private static final int UI_MODE_NIGHT_MASK = 0x30;
    private static final int UI_MODE_NIGHT_YES = 0x20;
    /** Offset of {@code uiMode} inside a ResTable_config block. */
    private static final int CONFIG_UI_MODE = 29;

    private ArscWriter() {
    }

    /** Data word of a dimension such as "72dp" or "16sp". */
    public static int dimension(String text) {
        int unit;
        String number;
        if (text.endsWith("dp")) {
            unit = UNIT_DP;
            number = text.substring(0, text.length() - 2);
        } else if (text.endsWith("sp")) {
            unit = UNIT_SP;
            number = text.substring(0, text.length() - 2);
        } else {
            throw new IllegalArgumentException("unit: " + text);
        }
        double v = Double.parseDouble(number);
        if (v == Math.rint(v)) {
            return ((int) v << 8) | unit;
        }
        return ((((int) Math.round(v * 128)) & 0xFFFFFF) << 8) | (1 << 4) | unit;
    }

    /** True when the configuration block is for night mode. */
    public static boolean isNight(byte[] config) {
        return config.length > CONFIG_UI_MODE && (config[CONFIG_UI_MODE] & UI_MODE_NIGHT_MASK) == UI_MODE_NIGHT_YES;
    }

    static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        }
        return out;
    }

    /**
     * The table for the entries whose layer is in {@code layers}; null when none qualifies. Colour entries
     * become references to framework colours, the night variant for night configurations.
     */
    public static byte[] build(StyleTable table, Set<String> layers) {
        return build(table, layers, null);
    }

    /** As {@link #build(StyleTable, Set)}, keeping only the entries of the given surfaces ({@code null}: all). */
    public static byte[] build(StyleTable table, Set<String> layers, Set<String> surfaces) {
        List<StyleTable.Entry> chosen = chosen(table, layers, surfaces);
        if (chosen.isEmpty()) {
            return null;
        }
        StyleTable.Layout layout = table.layout;
        TreeSet<Integer> typeIds = new TreeSet<>();
        TreeSet<String> keys = new TreeSet<>();
        for (StyleTable.Entry e : chosen) {
            typeIds.add((e.idValue() >> 16) & 0xFF);
            keys.add(e.name);
        }
        int maxType = typeIds.last();
        List<String> keyList = new ArrayList<>(keys);
        List<String> typeNames = new ArrayList<>();
        for (int i = 1; i <= maxType; i++) {
            StyleTable.TypeInfo info = layout.types.get(Integer.toString(i));
            typeNames.add(info != null ? info.name : "t" + i);
        }
        // File-backed entries (B12j vectors) point at a path in the table's global string pool; the engine serves that path's bytes.
        List<String> files = new ArrayList<>();
        for (StyleTable.Entry e : chosen) {
            if (e.isVector()) {
                files.add(e.file);
            }
        }
        byte[] typePool = utf8Pool(typeNames);
        byte[] keyPool = utf8Pool(keyList);

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (int tid : typeIds) {
            int ecount = layout.types.get(Integer.toString(tid)).entries;
            ByteBuffer spec = le(16 + 4 * ecount);
            spec.putShort((short) 0x0202).putShort((short) 16).putInt(16 + 4 * ecount);
            spec.put((byte) tid).put((byte) 0).putShort((short) 0).putInt(ecount);
            body.writeBytes(spec.array());
            TreeMap<Integer, StyleTable.Entry> mine = new TreeMap<>();
            List<String> configs = new ArrayList<>();
            for (StyleTable.Entry e : chosen) {
                if (((e.idValue() >> 16) & 0xFF) != tid) {
                    continue;
                }
                mine.put(e.idValue() & 0xFFFF, e);
                for (StyleTable.Config c : e.configs) {
                    if (!configs.contains(c.config)) {
                        configs.add(c.config);
                    }
                }
            }
            for (String cfgHex : configs) {
                byte[] cfg = hex(cfgHex);
                int[] offs = new int[ecount];
                java.util.Arrays.fill(offs, NO_ENTRY);
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                for (var me : mine.entrySet()) {
                    StyleTable.Entry e = me.getValue();
                    boolean has = false;
                    for (StyleTable.Config c : e.configs) {
                        has |= c.config.equals(cfgHex);
                    }
                    if (!has) {
                        continue;
                    }
                    int dtype;
                    int val;
                    if (e.isVector()) {
                        dtype = T_STRING;
                        val = files.indexOf(e.file);
                    } else if ("color".equals(e.type)) {
                        dtype = T_REF;
                        boolean night = isNight(cfg) && e.ref_night_id != null;
                        val = (int) Long.parseLong((night ? e.ref_night_id : e.ref_id).substring(2), 16);
                    } else if (e.isFloat()) {
                        dtype = T_FLOAT;
                        val = Float.floatToIntBits(Float.parseFloat(e.ours));
                    } else if ("integer".equals(e.type)) {
                        dtype = T_INT_DEC;
                        val = Integer.parseInt(e.ours);
                    } else {
                        dtype = T_DIM;
                        val = dimension(e.ours);
                    }
                    offs[me.getKey()] = data.size();
                    ByteBuffer ent = le(16);
                    ent.putShort((short) 8).putShort((short) 0).putInt(keyList.indexOf(e.name));
                    ent.putShort((short) 8).put((byte) 0).put((byte) dtype).putInt(val);
                    data.writeBytes(ent.array());
                }
                int hsz = 20 + cfg.length;
                int estart = hsz + 4 * ecount;
                ByteBuffer head = le(20);
                head.putShort((short) 0x0201).putShort((short) hsz).putInt(estart + data.size());
                head.put((byte) tid).put((byte) 0).putShort((short) 0).putInt(ecount).putInt(estart);
                body.writeBytes(head.array());
                body.writeBytes(cfg);
                ByteBuffer o = le(4 * ecount);
                for (int off : offs) {
                    o.putInt(off);
                }
                body.writeBytes(o.array());
                body.writeBytes(data.toByteArray());
            }
        }
        byte[] bodyBytes = body.toByteArray();
        int pkgHeader = 288;
        int pkgSize = pkgHeader + typePool.length + keyPool.length + bodyBytes.length;
        ByteBuffer pkg = le(pkgHeader);
        pkg.putShort((short) 0x0200).putShort((short) pkgHeader).putInt(pkgSize).putInt(layout.pkg_id);
        byte[] name = layout.pkg_name.getBytes(StandardCharsets.UTF_16LE);
        byte[] nameField = new byte[256];
        System.arraycopy(name, 0, nameField, 0, Math.min(name.length, 254));
        pkg.put(nameField);
        pkg.putInt(pkgHeader).putInt(maxType).putInt(pkgHeader + typePool.length).putInt(keyList.size()).putInt(0);
        byte[] globalPool = utf8Pool(files);
        int total = 12 + globalPool.length + pkgSize;
        ByteBuffer out = le(total);
        out.putShort((short) 0x0002).putShort((short) 12).putInt(total).putInt(1);
        out.put(globalPool).put(pkg.array()).put(typePool).put(keyPool).put(bodyBytes);
        return out.array();
    }

    /** The entries a bundle carries: their layer is on and they belong to a switched-on surface. */
    public static List<StyleTable.Entry> chosen(StyleTable table, Set<String> layers, Set<String> surfaces) {
        List<StyleTable.Entry> chosen = new ArrayList<>();
        for (StyleTable.Entry e : table.entries) {
            if (layers.contains(e.layer) && e.inSurfaces(table.surface, surfaces)) {
                chosen.add(e);
            }
        }
        return chosen;
    }

    private static ByteBuffer le(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static void length(ByteArrayOutputStream o, int n) {
        if (n < 0x80) {
            o.write(n);
        } else {
            o.write(0x80 | (n >> 8));
            o.write(n & 0xFF);
        }
    }

    private static byte[] utf8Pool(List<String> strings) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        int[] offs = new int[strings.size()];
        for (int i = 0; i < offs.length; i++) {
            offs[i] = body.size();
            byte[] b = strings.get(i).getBytes(StandardCharsets.UTF_8);
            length(body, strings.get(i).length());
            length(body, b.length);
            body.writeBytes(b);
            body.write(0);
        }
        while (body.size() % 4 != 0) {
            body.write(0);
        }
        int headerSize = 28;
        int stringsStart = headerSize + 4 * offs.length;
        int size = stringsStart + body.size();
        ByteBuffer out = le(size);
        out.putShort((short) 0x0001).putShort((short) headerSize).putInt(size).putInt(offs.length).putInt(0)
            .putInt(0x100).putInt(stringsStart).putInt(0);
        for (int o : offs) {
            out.putInt(o);
        }
        out.put(body.toByteArray());
        return out.array();
    }
}
