/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.look;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ArscPackTest {
    private static byte[] roundTrip(byte[] raw) {
        return ArscPack.decode(ArscPack.encode(raw), raw.length);
    }

    @Test
    void roundTripsRunsAndLiteralsAroundTheRunThreshold() {
        Random r = new Random(7);
        for (int run : new int[]{1, 7, 8, 9, 127, 128, 16383, 16384, 70000}) {
            for (byte fill : new byte[]{0, (byte) 0xFF}) {
                byte[] raw = new byte[3 + run + 5];
                r.nextBytes(raw);
                Arrays.fill(raw, 3, 3 + run, fill);
                assertArrayEquals(raw, roundTrip(raw), "run " + run);
            }
        }
        assertArrayEquals(new byte[0], roundTrip(new byte[0]));
        byte[] noise = new byte[5000];
        r.nextBytes(noise);
        assertArrayEquals(noise, roundTrip(noise));
    }

    @Test
    void aTableShapedBufferShrinksToAFewPercent() {
        byte[] raw = new byte[100_000];
        Arrays.fill(raw, (byte) 0xFF);
        for (int i = 0; i < 30; i++) {
            raw[i * 3000] = (byte) i;
            raw[i * 3000 + 1] = 0x7f;
        }
        byte[] packed = ArscPack.encode(raw);
        assertTrue(packed.length < raw.length / 20, "packed to " + packed.length);
        assertArrayEquals(raw, ArscPack.decode(packed, raw.length));
    }

    @Test
    void aDamagedOrMismatchedStreamIsRejectedNeverReadPastItsEnd() {
        byte[] raw = new byte[200];
        Arrays.fill(raw, 20, 150, (byte) 0xFF);
        byte[] packed = ArscPack.encode(raw);
        assertThrows(IllegalArgumentException.class, () -> ArscPack.decode(packed, raw.length - 1));
        assertThrows(IllegalArgumentException.class, () -> ArscPack.decode(packed, raw.length + 1));
        assertThrows(IllegalArgumentException.class, () -> ArscPack.decode(Arrays.copyOf(packed, packed.length - 3), raw.length));
        assertThrows(IllegalArgumentException.class, () -> ArscPack.decode(new byte[]{(byte) 0x80}, 10));
        assertThrows(IllegalArgumentException.class, () -> ArscPack.decode(new byte[]{3}, 10));      // kind 3
        assertThrows(IllegalArgumentException.class, () -> ArscPack.decode(new byte[]{(byte) (5 << 2)}, 10)); // literal of 5, none follow
    }
}
