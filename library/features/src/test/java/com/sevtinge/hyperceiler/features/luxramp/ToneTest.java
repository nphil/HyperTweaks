package com.sevtinge.hyperceiler.features.luxramp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ToneTest {
    @Test
    public void d65RoomOrZeroStrengthIsIdentity() {
        float[] id = ToneMath.matrix(ToneMath.D65_MIRED, 1f);
        float[] zero = ToneMath.matrix(1e6f / 3000f, 0f);
        for (int c = 0; c < 4; c++) {
            for (int r = 0; r < 4; r++) {
                float want = c == r ? 1f : 0f;
                assertEquals(want, id[c * 4 + r], 0.01f);
                assertEquals(want, zero[c * 4 + r], 1e-4f);
            }
        }
    }

    @Test
    public void warmRoomWarmsTheWhiteAndNeverClips() {
        float[] m = ToneMath.matrix(1e6f / 3000f, 1f);
        float r = m[0] + m[4] + m[8];
        float g = m[1] + m[5] + m[9];
        float b = m[2] + m[6] + m[10];
        assertTrue(r > g && g > b);
        assertEquals(1f, Math.max(r, Math.max(g, b)), 1e-4f);
        float[] cool = ToneMath.matrix(1e6f / 9000f, 1f);
        assertTrue(cool[2] + cool[6] + cool[10] > cool[0] + cool[4] + cool[8]);
    }

    @Test
    public void strengthIsPartialAndRoomIsClamped() {
        float full = ToneMath.matrix(1e6f / 3000f, 1f)[10];
        float half = ToneMath.matrix(1e6f / 3000f, 0.5f)[10];
        assertTrue(half > full && half < 1f);
        assertEquals(ToneMath.matrix(1e6f / 3000f, 1f)[10], ToneMath.matrix(1e6f / 1500f, 1f)[10], 1e-6f);
    }

    @Test
    public void smootherNeverStepsFasterThanTheLimitAndIgnoresSmallChanges() {
        ToneSmoother s = new ToneSmoother();
        float prev = s.applied();
        for (int i = 0; i < 400; i++) {
            float v = s.step(1e6f / 3000f, 0.25f);
            assertTrue(Math.abs(v - prev) <= ToneSmoother.MAX_MIRED_PER_S * 0.25f + 1e-4f);
            prev = v;
        }
        assertTrue(prev > ToneMath.D65_MIRED + 100);
        ToneSmoother quiet = new ToneSmoother();
        for (int i = 0; i < 200; i++) {
            assertEquals(ToneMath.D65_MIRED, quiet.step(ToneMath.D65_MIRED + 4f, 0.25f), 1e-4f);
        }
        ToneSmoother lost = new ToneSmoother();
        for (int i = 0; i < 400; i++) {
            lost.step(1e6f / 3000f, 0.25f);
        }
        float last = lost.applied();
        for (int i = 0; i < 1200; i++) {
            float v = lost.step(Float.NaN, 0.25f);
            assertTrue(v <= last + 1e-4f);
            last = v;
        }
        assertEquals(ToneMath.D65_MIRED, last, 6.5f);
    }
}
