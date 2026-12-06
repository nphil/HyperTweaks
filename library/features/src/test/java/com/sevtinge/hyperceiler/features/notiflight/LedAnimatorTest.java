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
    public void breatheSpendsItsEightBitStepsEvenlyNearBlack() {
        LedEffect fx = LedEffect.breathe(0xFF0000, 4000);
        LedAnimator a = new LedAnimator();
        a.setPlan(Plan.of(fx), 0);
        double ideal = 0;
        double shown = 0;
        int frames = 0;
        for (long t = 0; t < 4000; t += FRAME) {
            int out = a.frame(t);
            if (t >= LedAnimator.FADE_MS * 2) {
                ideal += 255 * Math.pow(fx.level(t), LedAnimator.GAMMA);
                shown += LedColor.red(out);
                frames++;
            }
        }
        assertTrue(frames > 200);
        assertEquals(ideal, shown, 2.0); // error diffusion: no drift, however small the levels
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
