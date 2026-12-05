/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.look;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/**
 * A resource table is mostly runs of 0x00 (type flags) and 0xFF (entries it does not carry); stored as is it makes a bundle of 100 KB
 * and more, which the hooked process reads, parses and decodes at every start. This stores the runs as lengths: a stream of
 * {@code varint(length << 2 | kind)}, kind 0 followed by {@code length} literal bytes, kind 1 = {@code length} bytes of 0x00,
 * kind 2 = {@code length} bytes of 0xFF. Decoding is a copy and a fill, no native code (a zlib stream costs more to start than it saves).
 */
public final class ArscPack {
    private static final int MIN_RUN = 8;

    private ArscPack() {
    }

    public static byte[] encode(byte[] raw) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int litStart = 0;
        int i = 0;
        while (i < raw.length) {
            byte c = raw[i];
            int j = i;
            if (c == 0 || c == (byte) 0xFF) {
                while (j < raw.length && raw[j] == c) {
                    j++;
                }
                if (j - i >= MIN_RUN) {
                    literal(out, raw, litStart, i);
                    varint(out, ((long) (j - i) << 2) | (c == 0 ? 1 : 2));
                    litStart = i = j;
                    continue;
                }
            }
            i++;
        }
        literal(out, raw, litStart, raw.length);
        return out.toByteArray();
    }

    /** The {@code length} bytes {@code encode} was given; IllegalArgumentException when the stream is damaged or does not add up to {@code length}. */
    public static byte[] decode(byte[] packed, int length) {
        if (length < 0) {
            throw new IllegalArgumentException("length");
        }
        byte[] out = new byte[length];
        int o = 0;
        int i = 0;
        while (i < packed.length) {
            long v = 0;
            int shift = 0;
            int b;
            do {
                if (i >= packed.length || shift > 28) {
                    throw new IllegalArgumentException("truncated length");
                }
                b = packed[i++];
                v |= (long) (b & 0x7f) << shift;
                shift += 7;
            } while ((b & 0x80) != 0);
            long run = v >>> 2;
            if (run > length - o) {
                throw new IllegalArgumentException("run past the end");
            }
            int n = (int) run;
            switch ((int) (v & 3)) {
                case 0 -> {
                    if (n > packed.length - i) {
                        throw new IllegalArgumentException("literal past the end");
                    }
                    System.arraycopy(packed, i, out, o, n);
                    i += n;
                }
                case 1 -> { /* the array is zero already */ }
                case 2 -> Arrays.fill(out, o, o + n, (byte) 0xFF);
                default -> throw new IllegalArgumentException("kind");
            }
            o += n;
        }
        if (o != length) {
            throw new IllegalArgumentException("short stream");
        }
        return out;
    }

    private static void literal(ByteArrayOutputStream out, byte[] raw, int from, int to) {
        if (to > from) {
            varint(out, (long) (to - from) << 2);
            out.write(raw, from, to - from);
        }
    }

    private static void varint(ByteArrayOutputStream out, long v) {
        while (v >= 0x80) {
            out.write((int) (v & 0x7f) | 0x80);
            v >>>= 7;
        }
        out.write((int) v);
    }
}
