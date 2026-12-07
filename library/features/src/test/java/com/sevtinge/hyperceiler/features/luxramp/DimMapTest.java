package com.sevtinge.hyperceiler.features.luxramp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DimMapTest {
    @Test
    public void stockFloorChangesNothing() {
        for (float b = 0.0018f; b <= 1f; b += 0.01f) {
            assertEquals(b, DimMap.backlight(b, 2f), 0f);
            assertEquals(1f, DimMap.scale(b, 2f), 0f);
        }
        assertEquals(2f, DimMap.stockNits(DimMap.B_MIN), 1e-4);
        assertEquals(600f, DimMap.stockNits(DimMap.B_NORMAL_MAX), 1e-3);
        assertEquals(800f, DimMap.stockNits(1f), 1e-3);
    }

    @Test
    public void aboveTheKneeNothingChangesWhateverTheFloor() {
        for (float b = DimMap.KNEE; b <= 1f; b += 0.02f) {
            assertEquals(b, DimMap.backlight(b, 0.1f), 0f);
            assertEquals(1f, DimMap.scale(b, 0.1f), 0f);
        }
    }

    @Test
    public void zoneIsMonotoneContinuousAndReachesTheFloor() {
        float floor = 0.1f;
        assertEquals(floor, DimMap.nits(DimMap.B_MIN, floor), 1e-5);
        assertEquals(DimMap.stockNits(DimMap.KNEE), DimMap.nits(DimMap.KNEE - 1e-6f, floor), 0.05);
        float prev = 0;
        for (float b = DimMap.B_MIN; b < DimMap.KNEE; b += 0.0005f) {
            float n = DimMap.nits(b, floor);
            assertTrue(n >= prev);
            prev = n;
            assertEquals(b, DimMap.brightness(n, floor), 2e-5);
        }
    }

    @Test
    public void backlightNeverBelowDriverMinimumAndLightNeverBelowWanted() {
        float floor = 0.1f;
        for (float b = DimMap.B_MIN; b < DimMap.KNEE; b += 0.0003f) {
            float backlight = DimMap.backlight(b, floor);
            int raw = (int) Math.ceil(backlight * DimMap.RAW_MAX);
            assertTrue(raw >= DimMap.RAW_MIN && raw <= DimMap.RAW_MAX);
            assertEquals(raw, Math.round(backlight * DimMap.RAW_MAX - 0.0f), 0);
            float s = DimMap.scale(b, floor);
            assertTrue(s > 0f && s <= 1f);
            float shown = DimMap.stockNits(raw / (float) DimMap.RAW_MAX) * s;
            assertEquals(DimMap.nits(b, floor), shown, DimMap.nits(b, floor) * 0.01f);
        }
        assertEquals(DimMap.RAW_MIN, (int) Math.ceil(DimMap.backlight(DimMap.B_MIN, 0.1f) * DimMap.RAW_MAX));
    }

    @Test
    public void offAndInvalidValuesPassThrough() {
        assertEquals(-1f, DimMap.backlight(-1f, 0.1f), 0f);
        assertEquals(0f, DimMap.backlight(0f, 0.1f), 0f);
        assertEquals(1f, DimMap.scale(-1f, 0.1f), 0f);
        assertEquals(2f, DimMap.clampFloor(Float.NaN), 0f);
        assertEquals(DimMap.FLOOR_MIN_NITS, DimMap.clampFloor(0f), 0f);
    }
}
