package com.sevtinge.hyperceiler.features.look;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * B12j: the binary XML of one {@code <vector>} drawable, built from the pack's data, for the file-backed entries of a style table (the
 * status bar's Wi-Fi and signal glyphs are served through the loader like any other resource: no hook, no per-icon code). A pack gives
 * the geometry ({@link Spec}); the name map says which fill the resource has (Xiaomi's own colour resource, or a plain colour for the
 * tinted variant). Attributes are written in resource id order, which the framework's parser assumes.
 */
public final class VectorXml {
    /** One vector of a design pack: a viewport, a size in dp and its paths. */
    public static final class Spec {
        public float w = 20;
        public float h = 20;
        public float vw = 20;
        public float vh = 20;
        public List<PathSpec> paths = new ArrayList<>();
    }

    /** A path: its data, its fill opacity (1 = opaque) and an outline width in viewport units around it (0 = none) that rounds its corners. */
    public static final class PathSpec {
        public String d;
        public float a = 1f;
        public float s = 0f;
    }

    private static final int ATTR_HEIGHT = 0x01010155;
    private static final int ATTR_WIDTH = 0x01010159;
    private static final int ATTR_VIEWPORT_W = 0x01010402;
    private static final int ATTR_VIEWPORT_H = 0x01010403;
    private static final int ATTR_FILL = 0x01010404;
    private static final int ATTR_PATH = 0x01010405;
    private static final int ATTR_STROKE = 0x01010406;
    private static final int ATTR_STROKE_W = 0x01010407;
    private static final int ATTR_JOIN = 0x0101040c;
    private static final int ATTR_FILL_ALPHA = 0x010104cc;
    private static final int[] ATTRS = {ATTR_HEIGHT, ATTR_WIDTH, ATTR_VIEWPORT_W, ATTR_VIEWPORT_H, ATTR_FILL, ATTR_PATH, ATTR_STROKE,
        ATTR_STROKE_W, ATTR_JOIN, ATTR_FILL_ALPHA};
    private static final String[] ATTR_NAMES = {"height", "width", "viewportWidth", "viewportHeight", "fillColor", "pathData",
        "strokeColor", "strokeWidth", "strokeLineJoin", "fillAlpha"};
    private static final int TYPE_REF = 0x01;
    private static final int TYPE_STRING = 0x03;
    private static final int TYPE_FLOAT = 0x04;
    private static final int TYPE_DIM = 0x05;
    private static final int TYPE_INT_DEC = 0x10;
    private static final int TYPE_COLOR = 0x1c;

    private VectorXml() {
    }

    /** True for a fill this class can write: {@code @0x7f0601fa} (a resource reference) or {@code #aarrggbb} / {@code #rrggbb}. */
    public static boolean validFill(String fill) {
        return fill != null && (fill.matches("@0x[0-9a-fA-F]{8}") || fill.matches("#[0-9a-fA-F]{6}") || fill.matches("#[0-9a-fA-F]{8}"));
    }

    private static int fillType(String fill) {
        return fill.startsWith("@") ? TYPE_REF : TYPE_COLOR;
    }

    private static int fillData(String fill) {
        if (fill.startsWith("@")) {
            return (int) Long.parseLong(fill.substring(3), 16);
        }
        long v = Long.parseLong(fill.substring(1), 16);
        return fill.length() == 7 ? (int) (0xFF000000L | v) : (int) v;
    }

    private static ByteBuffer le(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    public static byte[] build(Spec spec, String fill) {
        List<String> strings = new ArrayList<>(List.of(ATTR_NAMES));
        strings.add("android");
        strings.add("http://schemas.android.com/apk/res/android");
        strings.add("vector");
        strings.add("path");
        final int sPrefix = ATTRS.length;
        final int sUri = sPrefix + 1;
        final int sVector = sPrefix + 2;
        final int sPath = sPrefix + 3;
        int firstPathData = strings.size();
        for (PathSpec p : spec.paths) {
            strings.add(p.d);
        }

        byte[] pool = utf16Pool(strings);
        ByteBuffer resMap = le(8 + 4 * ATTRS.length);
        resMap.putShort((short) 0x0180).putShort((short) 8).putInt(8 + 4 * ATTRS.length);
        for (int id : ATTRS) {
            resMap.putInt(id);
        }

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(nsChunk(0x0100, sPrefix, sUri));
        List<int[]> rootAttrs = new ArrayList<>();
        rootAttrs.add(new int[]{0, -1, TYPE_DIM, ArscWriter.dimension(num(spec.h) + "dp")});
        rootAttrs.add(new int[]{1, -1, TYPE_DIM, ArscWriter.dimension(num(spec.w) + "dp")});
        rootAttrs.add(new int[]{2, -1, TYPE_FLOAT, Float.floatToIntBits(spec.vw)});
        rootAttrs.add(new int[]{3, -1, TYPE_FLOAT, Float.floatToIntBits(spec.vh)});
        body.writeBytes(startTag(sUri, sVector, rootAttrs));
        for (int i = 0; i < spec.paths.size(); i++) {
            PathSpec p = spec.paths.get(i);
            List<int[]> a = new ArrayList<>();
            a.add(new int[]{4, -1, fillType(fill), fillData(fill)});
            a.add(new int[]{5, firstPathData + i, TYPE_STRING, firstPathData + i});
            if (p.s > 0f) {
                a.add(new int[]{6, -1, fillType(fill), fillData(fill)});
                a.add(new int[]{7, -1, TYPE_FLOAT, Float.floatToIntBits(p.s)});
                a.add(new int[]{8, -1, TYPE_INT_DEC, 1});
            }
            if (p.a != 1f) {
                a.add(new int[]{9, -1, TYPE_FLOAT, Float.floatToIntBits(p.a)});
            }
            body.writeBytes(startTag(sUri, sPath, a));
            body.writeBytes(endTag(sPath));
        }
        body.writeBytes(endTag(sVector));
        body.writeBytes(nsChunk(0x0101, sPrefix, sUri));

        int total = 8 + pool.length + resMap.capacity() + body.size();
        ByteBuffer out = le(total);
        out.putShort((short) 0x0003).putShort((short) 8).putInt(total);
        out.put(pool).put(resMap.array()).put(body.toByteArray());
        return out.array();
    }

    private static String num(float f) {
        return f == Math.rint(f) ? Integer.toString((int) f) : Float.toString(f);
    }

    private static byte[] nsChunk(int type, int prefix, int uri) {
        ByteBuffer b = le(24);
        b.putShort((short) type).putShort((short) 16).putInt(24).putInt(1).putInt(-1).putInt(prefix).putInt(uri);
        return b.array();
    }

    /** Each attribute: {name index, raw string index or -1, data type, data}; every attribute is in the android namespace. */
    private static byte[] startTag(int uri, int name, List<int[]> attrs) {
        int size = 36 + 20 * attrs.size();
        ByteBuffer b = le(size);
        b.putShort((short) 0x0102).putShort((short) 16).putInt(size).putInt(1).putInt(-1);
        b.putInt(-1).putInt(name).putShort((short) 0x14).putShort((short) 0x14).putShort((short) attrs.size())
            .putShort((short) 0).putShort((short) 0).putShort((short) 0);
        for (int[] a : attrs) {
            b.putInt(uri).putInt(a[0]).putInt(a[1]).putShort((short) 8).put((byte) 0).put((byte) a[2]).putInt(a[3]);
        }
        return b.array();
    }

    private static byte[] endTag(int name) {
        ByteBuffer b = le(24);
        b.putShort((short) 0x0103).putShort((short) 16).putInt(24).putInt(1).putInt(-1).putInt(-1).putInt(name);
        return b.array();
    }

    private static byte[] utf16Pool(List<String> strings) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        int[] offs = new int[strings.size()];
        for (int i = 0; i < offs.length; i++) {
            offs[i] = body.size();
            String s = strings.get(i);
            int n = s.length();
            if (n > 0x7FFF) {
                throw new IllegalArgumentException("string too long for a vector pool");
            }
            body.write(n & 0xFF);
            body.write(n >> 8);
            body.writeBytes(s.getBytes(StandardCharsets.UTF_16LE));
            body.write(0);
            body.write(0);
        }
        while (body.size() % 4 != 0) {
            body.write(0);
        }
        int headerSize = 28;
        int stringsStart = headerSize + 4 * offs.length;
        int size = stringsStart + body.size();
        ByteBuffer out = le(size);
        out.putShort((short) 0x0001).putShort((short) headerSize).putInt(size).putInt(offs.length).putInt(0).putInt(0)
            .putInt(stringsStart).putInt(0);
        for (int o : offs) {
            out.putInt(o);
        }
        out.put(body.toByteArray());
        return out.array();
    }
}
