package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class LedAnimatorTest {
    private static final int FRAME = Breath.FRAME_MS;

    private static int red(int rgb) {
        return LedColor.red(rgb);
    }

    @Test
    public void easingStartsAtZeroEndsAtOneAndNeverGoesBack() {
        assertEquals(0f, Easing.emphasizedDecelerate(0f), 1e-4f);
        assertEquals(1f, Easing.emphasizedDecelerate(1f), 1e-4f);
        float last = 0f;
        for (int i = 1; i <= 100; i++) {
            float v = Easing.emphasizedDecelerate(i / 100f);
            assertTrue(v >= last);
            last = v;
        }
    }

    @Test
    public void oklabMixKeepsEndsAndStaysBrighterThanARawRgbMix() {
        assertEquals(0xFF0000, Oklab.mix(0xFF0000, 0x00FF00, 0f));
        assertEquals(0x00FF00, Oklab.mix(0xFF0000, 0x00FF00, 1f));
        int mid = Oklab.mix(0xFF0000, 0x00FF00, 0.5f);
        // a raw mix is (128,128,0): dark olive, r+g = 255
        assertTrue(LedColor.red(mid) + LedColor.green(mid) > 300);
    }

    @Test
    public void steadyColourIsExactAfterTheFade() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.solid(0x3366FF), 0);
        assertEquals(0x3366FF, a.frame(LedAnimator.FADE_MS + 1));
        assertFalse(a.moving(LedAnimator.FADE_MS + 1));
    }

    @Test
    public void breatheSpendsItsEightBitStepsEvenlyNearBlack() {
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.breathe(0xFF0000, 4000), 0);
        double ideal = 0;
        double shown = 0;
        int frames = 0;
        for (long t = 0; t < 4000; t += FRAME) {
            int out = a.frame(t);
            // after the first fade the ideal is the gamma curve of the breath itself
            if (t >= LedAnimator.FADE_MS * 2) {
                ideal += 255 * Math.pow(Breath.level(t, 4000), LedAnimator.GAMMA);
                shown += red(out);
                frames++;
            }
        }
        assertTrue(frames > 200);
        assertEquals(ideal, shown, 2.0); // error diffusion: no drift, however small the levels
    }

    @Test
    public void breatheNeverJumpsMoreThanOneStepNearBlackAndStaysInRange() {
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
    public void blinkIsDarkInItsOffTimeAndSoftAtTheEdges() {
        assertEquals(0f, LedAnimator.blinkLevel(1000, 500, 2000), 0f);
        assertEquals(0f, LedAnimator.blinkLevel(0, 500, 2000), 0f);
        assertEquals(1f, LedAnimator.blinkLevel(250, 500, 2000), 0f);
        float edge = LedAnimator.blinkLevel(LedAnimator.BLINK_RISE_MS / 2, 500, 2000);
        assertTrue(edge > 0f && edge < 1f);
        assertEquals(LedAnimator.blinkLevel(100, 500, 2000), LedAnimator.blinkLevel(2600, 500, 2000), 0f);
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
        int first = a.frame(now);
        assertTrue(Math.abs(red(first) - red(before)) <= 12);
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
        assertEquals(Map.of("red", 0, "green", 0, "blue", 0), lit);
        driver.solid(a.frame(t + 10_000));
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
    public void snapShowsTheColourAtOnceAtFullLevel() {
        LedAnimator a = new LedAnimator();
        a.snap(0x12AB34, 0);
        assertEquals(0x12AB34, a.frame(5));
        assertFalse(a.moving(5));
    }
}
