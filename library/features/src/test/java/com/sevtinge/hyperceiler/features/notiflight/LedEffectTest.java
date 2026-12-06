package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LedEffectTest {
    private static LedEffect.Builder fixed(LedEffect.Type type) {
        return new LedEffect.Builder().type(type).source(LedEffect.Source.FIXED).colors(0xFF0000);
    }

    @Test
    public void storedTextRoundTripsEveryField() {
        LedEffect fx = fixed(LedEffect.Type.CROSSFADE).colors(0xFF0000, 0x00FF00, 0x0000FF).period(7000)
            .on(321).off(1234).brightness(77).curve(Curve.SPRING).repeat(5).strobe(4).build();
        assertEquals(fx, LedEffect.parse(fx.serialize(), null));
        LedEffect own = new LedEffect.Builder().type(LedEffect.Type.BLINK).build();
        assertEquals(own, LedEffect.parse(own.serialize(), null));
    }

    @Test
    public void unreadableTextGivesTheFallbackAndBadPartsGetDefaults() {
        assertNull(LedEffect.parse("", null));
        assertNull(LedEffect.parse("garbage", null));
        assertEquals(LedEffect.APP, LedEffect.parse(null, LedEffect.APP));
        LedEffect fx = LedEffect.parse("type=blink;p=abc;br=9999;c=zz,00FF00;rep=-4;ease=nope", null);
        assertNotNull(fx);
        assertEquals(255, fx.brightness);
        assertEquals(0x00FF00, fx.color(0));
        assertEquals(0, fx.repeat);
        assertEquals(Curve.SMOOTH, fx.curve);
        assertEquals(LedEffect.DEFAULT_PERIOD_MS, fx.periodMs);
    }

    @Test
    public void rangesAreClamped() {
        LedEffect fx = fixed(LedEffect.Type.STROBE).period(1).on(1).off(9999999).brightness(0).strobe(99).repeat(1000).build();
        assertEquals(LedEffect.MIN_PERIOD_MS, fx.periodMs);
        assertEquals(LedEffect.MIN_ON_MS, fx.onMs);
        assertEquals(LedEffect.MAX_OFF_MS, fx.offMs);
        assertEquals(1, fx.brightness);
        assertEquals(LedEffect.MAX_STROBE, fx.strobeCount);
        assertEquals(LedEffect.MAX_REPEAT, fx.repeat);
    }

    @Test
    public void breatheGoesDarkUpDarkAndRepeats() {
        LedEffect fx = fixed(LedEffect.Type.BREATHE).period(4000).curve(Curve.SMOOTH).build();
        assertEquals(0f, fx.level(0), 1e-4f);
        assertEquals(1f, fx.level(2000), 1e-4f);
        assertEquals(fx.level(700), fx.level(4700), 1e-4f);
    }

    @Test
    public void fadeInRisesAndFadeOutFalls() {
        LedEffect in = fixed(LedEffect.Type.FADE_IN).period(2000).curve(Curve.LINEAR).build();
        LedEffect out = fixed(LedEffect.Type.FADE_OUT).period(2000).curve(Curve.LINEAR).build();
        assertEquals(0.25f, in.level(500), 1e-3f);
        assertEquals(0.75f, out.level(500), 1e-3f);
    }

    @Test
    public void blinkIsDarkInItsOffTimeAndSoftAtTheEdges() {
        LedEffect fx = fixed(LedEffect.Type.BLINK).on(500).off(2000).build();
        assertEquals(0f, fx.level(1000), 0f);
        assertEquals(0f, fx.level(0), 0f);
        assertEquals(1f, fx.level(250), 0f);
        float edge = fx.level(LedEffect.BLINK_RISE_MS / 2);
        assertTrue(edge > 0f && edge < 1f);
        assertEquals(fx.level(100), fx.level(2600), 0f);
    }

    @Test
    public void strobeFlashesItsCountThenPauses() {
        LedEffect fx = fixed(LedEffect.Type.STROBE).strobe(3).period(1000).build();
        int flashes = 0;
        float last = 0;
        for (long t = 0; t < 1000; t += 5) {
            float l = fx.level(t);
            if (l > 0.5f && last <= 0.5f) {
                flashes++;
            }
            last = l;
        }
        assertEquals(3, flashes);
        assertEquals(0f, fx.level(700), 0f);
    }

    @Test
    public void crossfadeVisitsEveryColourAndLoops() {
        LedEffect fx = fixed(LedEffect.Type.CROSSFADE).colors(0xFF0000, 0x00FF00, 0x0000FF).period(3000).build();
        assertEquals(0xFF0000, fx.rgb(0));
        assertEquals(0x00FF00, fx.rgb(1000));
        assertEquals(0x0000FF, fx.rgb(2000));
        assertEquals(fx.rgb(300), fx.rgb(3300));
        int mid = fx.rgb(500);
        assertTrue(LedColor.red(mid) > 100 && LedColor.green(mid) > 100); // a clean mix, not near black
    }

    @Test
    public void rainbowTurnsThroughTheHues() {
        LedEffect fx = fixed(LedEffect.Type.RAINBOW).period(6000).build();
        assertEquals(0xFF0000, fx.rgb(0));
        assertEquals(0x00FF00, fx.rgb(2000));
        assertEquals(0x0000FF, fx.rgb(4000));
    }

    @Test
    public void aFiniteEffectEndsAtItsRestingLevelAndStopsRunning() {
        LedEffect pulse = fixed(LedEffect.Type.BREATHE).period(1000).repeat(2).build();
        assertTrue(pulse.running(1999));
        assertFalse(pulse.running(2000));
        assertEquals(0f, pulse.level(2500), 0f);
        LedEffect in = fixed(LedEffect.Type.FADE_IN).period(1000).repeat(1).build();
        assertEquals(1f, in.level(5000), 0f);
        assertEquals(-1, fixed(LedEffect.Type.SOLID).repeat(3).build().totalMs());
    }

    @Test
    public void nextChangeSkipsDarkAndHeldPhases() {
        LedEffect fx = fixed(LedEffect.Type.BLINK).on(500).off(2000).build();
        assertEquals(0, fx.nextChangeMs(10)); // rising
        assertEquals(500 - LedEffect.BLINK_FALL_MS - 200, fx.nextChangeMs(200)); // held on
        assertEquals(1500, fx.nextChangeMs(1000)); // dark
        assertEquals(0, fixed(LedEffect.Type.BREATHE).build().nextChangeMs(10));
    }

    @Test
    public void ownAndPaletteColoursAreFilledIn() {
        LedEffect own = new LedEffect.Builder().type(LedEffect.Type.SOLID).build();
        assertEquals(0x123456, own.resolved(0x123456, null).color(0));
        LedEffect pal = new LedEffect.Builder().type(LedEffect.Type.CROSSFADE).source(LedEffect.Source.PALETTE).build();
        LedEffect r = pal.resolved(0x111111, new int[]{0xAA0000, 0x00BB00});
        assertEquals(2, r.colorCount());
        assertEquals(0x00BB00, r.color(1));
        assertEquals(LedEffect.Source.FIXED, r.source);
    }

    @Test
    public void builtInPresetsAllExistAndSurviveStorage() {
        for (String id : Presets.BUILT_IN) {
            LedEffect fx = Presets.builtIn(id);
            assertNotNull(id, fx);
            assertEquals(id, fx, LedEffect.parse(fx.serialize(), null));
        }
        assertNull(Presets.builtIn("nope"));
    }

    @Test
    public void savedPresetsKeepNamesWithOddCharacters() {
        java.util.TreeMap<String, LedEffect> saved = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        saved.put("Mum | 100%", Presets.builtIn("aurora"));
        saved.put("calm", Presets.builtIn("slow_breathe"));
        java.util.Map<String, LedEffect> back = Presets.parseSaved(Presets.serializeSaved(saved));
        assertEquals(saved, back);
    }
}
