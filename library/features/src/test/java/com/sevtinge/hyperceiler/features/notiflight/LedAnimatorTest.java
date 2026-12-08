package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class LedAnimatorTest {
    private static final int FRAME = LedAnimator.FRAME_MS;

    @Test
    public void easingStartsAtZeroEndsAtOneAndNeverGoesBack() {
        for (Curve c : Curve.values()) {
            assertEquals(c.name(), 0f, c.apply(0f), 1e-3f);
            assertEquals(c.name(), 1f, c.apply(1f), 1e-3f);
            float last = 0f;
            for (int i = 1; i <= 100; i++) {
                float v = c.apply(i / 100f);
                assertTrue(c.name() + " goes back at " + i, v >= last - 1e-5f && v <= 1f + 1e-5f);
                last = v;
            }
        }
    }

    @Test
    public void oklabMixKeepsEndsAndStaysBrighterThanARawRgbMix() {
        assertEquals(0xFF0000, Oklab.mix(0xFF0000, 0x00FF00, 0f));
        assertEquals(0x00FF00, Oklab.mix(0xFF0000, 0x00FF00, 1f));
        int mid = Oklab.mix(0xFF0000, 0x00FF00, 0.5f);
        assertTrue(LedColor.red(mid) + LedColor.green(mid) > 300); // a raw mix is dark olive: r+g = 255
    }

    @Test
    public void steadyColourIsExactAfterTheFade() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.solid(0x3366FF), 0);
        assertEquals(0x3366FF, a.frame(LedAnimator.FADE_MS + 1));
        assertFalse(a.moving(LedAnimator.FADE_MS + 1));
    }

    @Test
    public void breatheSpendsItsEightBitStepsEvenlyAboveTheDitherFloor() {
        LedEffect fx = LedEffect.breathe(0xFF0000, 4000);
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.of(fx), 0);
        double ideal = 0;
        double shown = 0;
        int frames = 0;
        for (long t = 0; t < 4000; t += FRAME) {
            int out = a.frame(t);
            double want = 255 * Math.pow(fx.level(t), LedAnimator.GAMMA);
            if (t >= LedAnimator.FADE_MS * 2 && want >= LedAnimator.DITHER_FROM) {
                ideal += want;
                shown += LedColor.red(out);
                frames++;
            }
        }
        assertTrue(frames > 100);
        assertEquals(ideal, shown, 2.5); // error diffusion: no drift while the light is bright enough to dither
    }

    /** Hue (degrees) error between what the LED shows and the wanted colour; 0 for a dark LED. */
    private static float hueError(int shown, int wanted) {
        float d = Math.abs(LedColor.hue(shown) - LedColor.hue(wanted));
        return Math.min(d, 360f - d);
    }

    @Test
    public void hueStaysConstantAtEveryStepOfAFade() {
        int[] colours = {0xFFA000 /* yellow */, 0xFF8000 /* orange */, 0xFFFFFF /* white */, 0xAA00FF /* purple */,
            0x00C8FF /* cyan */, 0xFF2060 /* pink */};
        for (int wanted : colours) {
            LedAnimator a = new LedAnimator();
            a.setPlan(Plan.breathe(wanted, 4000), 0);
            for (long t = 0; t < 12000; t += FRAME) {
                int out = a.frame(t);
                int peak = Math.max(LedColor.red(out), Math.max(LedColor.green(out), LedColor.blue(out)));
                if (peak >= 4) { // below that one step of a weak channel is more than 8 degrees
                    assertTrue(String.format("%06X at %d: shown %06X, hue off by %.1f", wanted, t, out, hueError(out, wanted)),
                        hueError(out, wanted) <= 8f);
                }
                // a channel never drops out while a colour that wants it is clearly lit
                if (peak >= 3 && LedColor.red(wanted) > 0) {
                    assertTrue(String.format("%06X at %d: red dropped, shown %06X", wanted, t, out), LedColor.red(out) > 0);
                }
            }
        }
    }

    @Test
    public void everyChannelGoesDarkAndLightOnlyOncePerPulse() {
        int[] colours = {0xFFA000, 0xFF8000, 0xFFFFFF, 0xAA00FF};
        for (int wanted : colours) {
            LedAnimator a = new LedAnimator();
            int period = 4000;
            a.setPlan(Plan.breathe(wanted, period), 0);
            for (long t = 0; t < period; t += FRAME) {
                a.frame(t); // settle the fade in
            }
            int[] lastLit = new int[3];
            int[] changes = new int[3];
            int[] turns = new int[3];
            int[] lastDir = new int[3];
            int[] prev = new int[3];
            boolean first = true;
            for (long t = period; t < 2L * period; t += FRAME) {
                int out = a.frame(t);
                for (int c = 0; c < 3; c++) {
                    int v = (out >> (16 - 8 * c)) & 0xFF;
                    if (!first) {
                        if ((v > 0) != (prev[c] > 0)) {
                            changes[c]++;
                        }
                        int dir = Integer.compare(v, prev[c]);
                        if (dir != 0) {
                            if (lastDir[c] != 0 && dir != lastDir[c] && Math.max(v, prev[c]) < LedAnimator.DITHER_FROM) {
                                turns[c]++;
                            }
                            lastDir[c] = dir;
                        }
                    }
                    prev[c] = v;
                }
                first = false;
            }
            for (int c = 0; c < 3; c++) {
                assertTrue(String.format("%06X channel %d on/off %d times", wanted, c, changes[c]), changes[c] <= 2);
                // near the floor a channel only ever falls, rests, then only rises
                assertTrue(String.format("%06X channel %d reversed %d times below the dither floor", wanted, c, turns[c]),
                    turns[c] <= 1);
            }
        }
    }

    @Test
    public void aWobblingBrightnessNearTheFloorDoesNotChatter() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.solid(0xFFA000), 0);
        a.frame(LedAnimator.FADE_MS + 1);
        int changes = 0;
        int last = -1;
        // scale wobbling by +-3 % around the point where the dominant channel would round between 1 and 2 steps
        float centre = (float) Math.pow(1.5 / 255.0, 1 / LedAnimator.GAMMA);
        for (int i = 0; i < 200; i++) {
            a.setScale(centre * (1f + (i % 2 == 0 ? 0.03f : -0.03f)));
            int out = a.frame(LedAnimator.FADE_MS + 1 + i * FRAME);
            if (last >= 0 && out != last) {
                changes++;
            }
            last = out;
        }
        assertTrue("changed " + changes + " times", changes <= 1);
    }

    @Test
    public void breatheNeverJumpsMoreThanTwoStepsNearBlack() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.breathe(0x00FF00, 4000), 0);
        int last = 0;
        for (long t = 0; t < 8000; t += FRAME) {
            int g = LedColor.green(a.frame(t));
            assertTrue(g >= 0 && g <= 255);
            if (last < 8 && g < 8) {
                assertTrue("jump " + last + "->" + g + " at " + t, Math.abs(g - last) <= 2);
            }
            last = g;
        }
    }

    @Test
    public void changingEffectContinuesFromWhatIsShownWithNoJump() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.blink(0xFF0000, 500, 2000), 0);
        int before = 0;
        for (long t = 0; t <= 300; t += FRAME) {
            before = a.frame(t);
        }
        long now = 300 + FRAME;
        a.setPlan(Plan.breathe(0x0000FF, 3000), now);
        assertTrue(Math.abs(LedColor.red(a.frame(now)) - LedColor.red(before)) <= 12);
    }

    @Test
    public void clearEndsAtZeroOnEveryChannelAndStaysThere() throws IOException {
        Map<String, Integer> lit = new HashMap<>();
        SysfsLedDriver driver = new SysfsLedDriver((ch, file, v) -> {
            if (file.equals("brightness")) {
                lit.put(ch, Integer.parseInt(v));
            }
        });
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.breathe(0xFFA040, 3000), 0);
        long t = 0;
        for (; t < 1700; t += FRAME) {
            driver.solid(a.frame(t));
        }
        a.setPlan(Plan.OFF, t);
        do {
            t += FRAME;
            driver.solid(a.frame(t));
        } while (a.moving(t));
        assertEquals(0, a.frame(t + FRAME));
        assertEquals(0, a.restingFrame());
        assertEquals(Map.of("red", 0, "green", 0, "blue", 0), lit);
    }

    @Test
    public void clearOnAFreshAnimatorIsAlsoDark() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.solid(0xFFFFFF), 0);
        a.frame(1000);
        a.clear();
        assertEquals(0, a.frame(2000));
    }

    @Test
    public void theBrightnessScaleDimsEveryEffectAndNeverBelowOneStepWhileLit() {
        LedAnimator full = new LedAnimator();
        LedAnimator dim = new LedAnimator();
        dim.setScale(0.3f);
        full.setPlan(Plan.solid(0xFFFFFF), 0);
        dim.setPlan(Plan.solid(0xFFFFFF), 0);
        long t = LedAnimator.FADE_MS + 1;
        assertTrue(LedColor.red(dim.frame(t)) < LedColor.red(full.frame(t)) / 4);
        LedAnimator faint = new LedAnimator();
        faint.setScale(0.02f);
        faint.setPlan(Plan.solid(0x00FF00), 0);
        faint.frame(t);
        assertTrue(LedColor.green(faint.restingFrame()) >= 1);
    }

    @Test
    public void theEffectsOwnBrightnessAppliesToo() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.of(LedEffect.solid(0xFFFFFF).edit().brightness(128).build()), 0);
        int out = LedColor.red(a.frame(LedAnimator.FADE_MS + 1));
        assertTrue("got " + out, out > 40 && out < 80); // (128/255)^2.2 of 255
    }

    @Test
    public void aBlinkSleepsThroughItsDarkAndHeldPhases() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.blink(0xFF0000, 500, 2500), 0);
        long t = LedAnimator.FADE_MS + 600; // after the blink's on time
        a.frame(t);
        assertTrue(a.moving(t));
        assertTrue(a.steadyForMs(t) > 1500);
        assertEquals(0, a.steadyForMs(50)); // still fading in
    }

    @Test
    public void aFiniteEffectStopsMovingWhenItIsDone() {
        LedAnimator a = new LedAnimator();
        LedEffect once = new LedEffect.Builder().type(LedEffect.Type.BREATHE).source(LedEffect.Source.FIXED)
            .colors(0xFF0000).period(1000).repeat(1).build();
        a.setPlan(Plan.of(once), 0);
        assertTrue(a.moving(500));
        assertFalse(a.moving(1500));
        assertEquals(0, a.frame(1500));
    }
}
