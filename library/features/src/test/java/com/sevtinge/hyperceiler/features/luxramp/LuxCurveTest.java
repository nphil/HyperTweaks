package com.sevtinge.hyperceiler.features.luxramp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LuxCurveTest {
    @Test
    public void stockTableIsReproducedAtItsPointsAndNeverOvershoots() {
        assertEquals(3.5f, LuxCurve.stockNits(0), 1e-4);
        assertEquals(36f, LuxCurve.stockNits(10), 1e-3);
        assertEquals(600f, LuxCurve.stockNits(10500), 1e-2);
        assertEquals(800f, LuxCurve.stockNits(1e6f), 1e-4);
        float prev = 0;
        for (float lux = 0; lux < 60000; lux += 3.7f) {
            float n = LuxCurve.stockNits(lux);
            assertTrue("monotone at " + lux, n >= prev - 1e-3f);
            assertTrue("cap at " + lux + " = " + n, n <= 800.01f);
            prev = n;
        }
    }

    @Test
    public void neutralOffsetKeepsStockAndOffsetMovesItTheRightWay() {
        assertEquals(LuxCurve.stockNits(300), LuxCurve.nits(300, 0f, 2f), 0.01);
        assertTrue(LuxCurve.nits(300, 0.5f, 2f) > LuxCurve.stockNits(300));
        assertTrue(LuxCurve.nits(300, -0.5f, 2f) < LuxCurve.stockNits(300));
        assertEquals(800f, LuxCurve.nits(1e6f, 1f, 2f), 1e-3);
    }

    @Test
    public void floorLimitsTheDarkEndAndSunlightOpensOnlyAboveTheNormalMax() {
        assertEquals(0.5f, LuxCurve.nits(0, -1f, 0.5f), 1e-4);
        assertTrue(LuxCurve.nits(0, -1f, 0.5f) >= 0.5f);
        assertFalse(LuxCurve.wantsSunlight(6000, 0f, 2f));
        assertTrue(LuxCurve.wantsSunlight(6000, 0.6f, 2f));
        assertTrue(LuxCurve.wantsSunlight(12000, 0f, 2f));
    }
}
