package com.sevtinge.hyperceiler.features.luxramp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class LuxLearnTest {
    private static final long DAY = 24L * 3600;

    /** A move at this light asking for {@code factor} times the curve (taste 0, floor 2 nits), learned. */
    private static LuxLearn.Sample move(long t, float lux, float factor, int status) {
        float base = LuxCurve.nits(lux, 0f, 2f);
        return new LuxLearn.Sample(t, lux, base, base, base * factor, status);
    }

    private static LuxLearn.Table build(List<LuxLearn.Sample> s) {
        return LuxLearn.build(s, 0f, 2f);
    }

    @Test
    public void nothingLearnedGivesNoTable() {
        assertNull(build(new ArrayList<>()));
        List<LuxLearn.Sample> s = new ArrayList<>();
        s.add(move(0, 50, 1.3f, LuxLearn.UNDONE));
        s.add(move(1, 50, 1.3f, LuxLearn.REVERSED));
        s.add(move(2, 50, 1.3f, LuxLearn.FAST));
        assertNull(build(s));
    }

    @Test
    public void oneMoveShiftsTheCurveMostOfTheWayAndFadesWithDistance() {
        List<LuxLearn.Sample> s = new ArrayList<>();
        s.add(move(0, 50, 1.3f, LuxLearn.LEARNED));
        LuxLearn.Table t = build(s);
        assertNotNull(t);
        float base = LuxCurve.nits(50, 0f, 2f);
        float learned = t.nits(50);
        assertTrue("moved up: " + learned / base, learned / base > 1.15f);
        assertTrue("not all the way: " + learned / base, learned / base < 1.3f);
        // neighbours move less, far away does not move
        float near = t.nits(80) / LuxCurve.nits(80, 0f, 2f);
        assertTrue(near > 1.0f && near < learned / base);
        assertEquals(1f, t.nits(5000) / LuxCurve.nits(5000, 0f, 2f), 0.02f);
        assertEquals(1f, t.nits(0) / LuxCurve.nits(0, 0f, 2f), 0.02f);
    }

    @Test
    public void newerMovesCountMoreThanOlderOnes() {
        List<LuxLearn.Sample> s = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            s.add(move(i * 100, 200, 1.5f, LuxLearn.LEARNED));
        }
        float before = build(s).nits(200);
        for (int i = 4; i < 8; i++) {
            s.add(move(i * 100, 200, 0.8f, LuxLearn.LEARNED));
        }
        float after = build(s).nits(200);
        float base = LuxCurve.nits(200, 0f, 2f);
        assertTrue(before / base > 1.3f);
        assertTrue("recent dimmer wins: " + after / base, after / base < 1.0f);
        // the same eight moves in the other order end up on the brighter side
        List<LuxLearn.Sample> r = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            r.add(move(i * 100, 200, 0.8f, LuxLearn.LEARNED));
        }
        for (int i = 4; i < 8; i++) {
            r.add(move(i * 100, 200, 1.5f, LuxLearn.LEARNED));
        }
        assertTrue(build(r).nits(200) / base > 1.2f);
    }

    @Test
    public void learnedCurveNeverFallsWithRisingLight() {
        List<LuxLearn.Sample> s = new ArrayList<>();
        // a dim wish at 100 lux and a bright wish at 30 lux would cross the curve; the result must still not fall
        s.add(move(0, 30, 2.2f, LuxLearn.LEARNED));
        s.add(move(10, 100, 0.45f, LuxLearn.LEARNED));
        s.add(move(20, 100, 0.45f, LuxLearn.LEARNED));
        s.add(move(30, 1500, 0.6f, LuxLearn.LEARNED));
        s.add(move(40, 6, 1.9f, LuxLearn.LEARNED));
        LuxLearn.Table t = build(s);
        float prev = 0;
        for (float lux = 0; lux < 60000; lux += 0.9f + lux * 0.01f) {
            float n = t.nits(lux);
            assertTrue("rising at " + lux + ": " + n + " < " + prev, n >= prev - 1e-3f);
            assertTrue(n >= 2f - 1e-3f && n <= 800f + 1e-2f);
            prev = n;
        }
    }

    @Test
    public void bigChangesAreTemporaryUnlessTheyKeepComingBack() {
        assertEquals(LuxLearn.LEARNED, LuxLearn.classify(0.9f, false));
        assertEquals(LuxLearn.LEARNED, LuxLearn.classify(-0.9f, false));
        assertEquals(LuxLearn.LARGE, LuxLearn.classify(1.2f, false));
        assertEquals(LuxLearn.LARGE, LuxLearn.classify(-1.2f, false));
        assertEquals(LuxLearn.FAST, LuxLearn.classify(0.2f, true));

        List<LuxLearn.Sample> s = new ArrayList<>();
        s.add(move(0, 60, 3.6f, LuxLearn.LARGE));
        s.add(move(2 * DAY, 66, 3.4f, LuxLearn.LARGE));
        assertNull("two are not enough", build(s));
        s.add(move(5 * DAY, 55, 3.8f, LuxLearn.LARGE));
        LuxLearn.Table t = build(s);
        assertNotNull("three in a week count", t);
        assertTrue(t.nits(60) / LuxCurve.nits(60, 0f, 2f) > 1.3f);

        // three, but spread over more than a week, or at different light, or in different directions: still temporary
        List<LuxLearn.Sample> slow = new ArrayList<>();
        slow.add(move(0, 60, 3.6f, LuxLearn.LARGE));
        slow.add(move(9 * DAY, 60, 3.6f, LuxLearn.LARGE));
        slow.add(move(18 * DAY, 60, 3.6f, LuxLearn.LARGE));
        assertNull(build(slow));
        List<LuxLearn.Sample> apart = new ArrayList<>();
        apart.add(move(0, 20, 3.6f, LuxLearn.LARGE));
        apart.add(move(DAY, 200, 3.6f, LuxLearn.LARGE));
        apart.add(move(2 * DAY, 2000, 3.6f, LuxLearn.LARGE));
        assertNull(build(apart));
        List<LuxLearn.Sample> mixed = new ArrayList<>();
        mixed.add(move(0, 60, 3.6f, LuxLearn.LARGE));
        mixed.add(move(DAY, 60, 0.25f, LuxLearn.LARGE));
        mixed.add(move(2 * DAY, 60, 3.6f, LuxLearn.LARGE));
        assertNull(build(mixed));
    }

    @Test
    public void aMoveBackWithinAMinuteMarksTheFirstAsTemporary() {
        LuxLearn.Sample first = move(1000, 80, 1.5f, LuxLearn.LEARNED);
        float curve = first.curveNits;
        assertTrue(LuxLearn.isReversal(first, 1030, 85, curve * 1.05f));
        assertTrue(LuxLearn.isReversal(first, 1030, 85, curve * 0.8f));
        assertFalse("a small correction is not a reversal", LuxLearn.isReversal(first, 1030, 85, curve * 1.35f));
        assertFalse("too late", LuxLearn.isReversal(first, 1061, 85, curve));
        assertFalse("different light", LuxLearn.isReversal(first, 1030, 900, curve));
        assertFalse("nothing before", LuxLearn.isReversal(null, 1030, 85, curve));
        assertFalse("an ignored sample cannot be reversed", LuxLearn.isReversal(first.withStatus(LuxLearn.UNDONE), 1030, 85, curve));
    }

    @Test
    public void fastChangingLightIsIgnored() {
        assertFalse(LuxLearn.luxFast(50, 62));
        assertFalse(LuxLearn.luxFast(0, 1));
        assertTrue(LuxLearn.luxFast(50, 120));
        assertTrue(LuxLearn.luxFast(5, 40));
    }

    @Test
    public void summariesSayWhatThePersonPrefersInOrderOfLight() {
        List<LuxLearn.Sample> s = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            s.add(move(i * 60, 50, 1.3f, LuxLearn.LEARNED));
            s.add(move(i * 60 + 5, 1000, 0.7f, LuxLearn.LEARNED));
        }
        List<LuxLearn.Summary> out = LuxLearn.summaries(build(s), 4);
        assertEquals(2, out.size());
        assertTrue(out.get(0).lux > 35 && out.get(0).lux < 70);
        assertTrue("brighter at 50: " + out.get(0).percent, out.get(0).percent > 15 && out.get(0).percent < 35);
        assertTrue(out.get(1).lux > 700 && out.get(1).lux < 1400);
        assertTrue("dimmer at 1000: " + out.get(1).percent, out.get(1).percent < -15);
        assertTrue(LuxLearn.summaries(null, 4).isEmpty());
    }

    @Test
    public void theHoldKeepsTheMoveAtItsLightAndFadesAway() {
        assertEquals(0.5f, LuxLearn.holdLn(100, 100, 0.5f), 1e-6);
        float half = LuxLearn.holdLn(140, 100, 0.5f);
        assertTrue(half > 0.2f && half < 0.5f);
        assertEquals(0f, LuxLearn.holdLn(300, 100, 0.5f), 0f);
        assertEquals(0f, LuxLearn.holdLn(30, 100, 0.5f), 0f);
        assertEquals(0f, LuxLearn.holdLn(100, 100, 0f), 0f);
    }

    @Test
    public void storageRoundTripsAndSurvivesDamage() {
        List<LuxLearn.Sample> s = new ArrayList<>();
        s.add(move(1_800_000_000L, 52.5f, 1.3f, LuxLearn.LEARNED));
        s.add(move(1_800_000_100L, 4.25f, 0.4f, LuxLearn.LARGE));
        String text = LuxLearn.format(s, 3, 1, true);
        LuxLearn.Store st = LuxLearn.parse(text);
        assertEquals(2, st.samples.size());
        assertEquals(3, st.undoAck);
        assertEquals(1, st.resetAck);
        assertTrue(st.paused);
        assertEquals(LuxLearn.LARGE, st.samples.get(1).status);
        assertEquals(52.5f, st.samples.get(0).lux, 1e-3);
        assertEquals(s.get(0).userNits, st.samples.get(0).userNits, s.get(0).userNits * 1e-3f);

        LuxLearn.Store damaged = LuxLearn.parse(text + "\nnot,a,line\n12,x,1,1,1,0\n");
        assertEquals(2, damaged.samples.size());
        assertTrue(LuxLearn.parse("garbage").samples.isEmpty());
        assertTrue(LuxLearn.parse(null).samples.isEmpty());
        assertTrue(LuxLearn.parse("v1|x|y").samples.isEmpty());
    }

    @Test
    public void onlyTheNewestSamplesAreKept() {
        List<LuxLearn.Sample> s = new ArrayList<>();
        for (int i = 0; i < LuxLearn.MAX_SAMPLES + 30; i++) {
            s.add(move(i, 50, 1.1f, LuxLearn.LEARNED));
        }
        LuxLearn.Store st = LuxLearn.parse(LuxLearn.format(s, 0, 0, false));
        assertEquals(LuxLearn.MAX_SAMPLES, st.samples.size());
        assertEquals(30, st.samples.get(0).timeSec);
    }
}
