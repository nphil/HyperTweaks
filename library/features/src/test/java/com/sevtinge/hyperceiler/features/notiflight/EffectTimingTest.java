package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EffectTimingTest {
    @Test
    public void breathUpdatesAtMostTwentyTimesASecond() {
        assertTrue(1000 / Breath.STEP_MS <= 20);
    }

    @Test
    public void breathStartsDarkPeaksInTheMiddleAndRepeats() {
        assertEquals(0f, Breath.level(0, 4000), 0.0001f);
        assertEquals(1f, Breath.level(2000, 4000), 0.0001f);
        assertEquals(Breath.level(700, 4000), Breath.level(4700, 4000), 0.0001f);
        for (long t = 0; t < 9000; t += Breath.STEP_MS) {
            float l = Breath.level(t, 3000);
            assertTrue(l >= 0f && l <= 1f);
        }
    }

    @Test
    public void breathPeriodIsClampedAndDefaulted() {
        assertEquals(Breath.DEFAULT_PERIOD_MS, Breath.periodFor(0, 0));
        assertEquals(Breath.MIN_PERIOD_MS, Breath.periodFor(100, 100));
        assertEquals(Breath.MAX_PERIOD_MS, Breath.periodFor(60000, 60000));
        assertEquals(2500, Breath.periodFor(500, 2000));
    }

    @Test
    public void rainbowTurnsTwiceAndEnds() {
        assertEquals(0xFF0000, Rainbow.colorAt(0));
        assertEquals(Rainbow.colorAt(500), Rainbow.colorAt(3500));
        assertTrue(!Rainbow.finished(Rainbow.DURATION_MS - 1));
        assertTrue(Rainbow.finished(Rainbow.DURATION_MS));
    }
}
