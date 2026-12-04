package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DynamicRefreshCeilingTest {
    private static final float D = 0f;

    @Test
    public void dynamicDefaultRangeRisesToPanelMax() {
        assertEquals(144f, DynamicRefreshCeiling.ceiling(0f, 120f, true, 120f, 120f, 144f), D);
    }

    @Test
    public void floatNoiseInRatesIsTolerated() {
        assertEquals(144.00002f, DynamicRefreshCeiling.ceiling(0f, 120.00001f, true, 120f, 120f, 144.00002f), D);
    }

    @Test
    public void customModeIsLeftAlone() {
        assertEquals(120f, DynamicRefreshCeiling.ceiling(0f, 120f, false, 120f, 120f, 144f), D);
    }

    @Test
    public void sceneLimitsBelowTheCeilingAreLeftAlone() {
        assertEquals(90f, DynamicRefreshCeiling.ceiling(0f, 90f, true, 120f, 120f, 144f), D);
        assertEquals(60f, DynamicRefreshCeiling.ceiling(0f, 60f, true, 120f, 120f, 144f), D);
    }

    @Test
    public void rangeNotBuiltFromTheStoredRateIsLeftAlone() {
        assertEquals(120f, DynamicRefreshCeiling.ceiling(0f, 120f, true, 90f, 120f, 144f), D);
    }

    @Test
    public void fixedRangeWithAFloorIsLeftAlone() {
        assertEquals(120f, DynamicRefreshCeiling.ceiling(120f, 120f, true, 120f, 120f, 144f), D);
        assertEquals(120f, DynamicRefreshCeiling.ceiling(60f, 120f, true, 120f, 120f, 144f), D);
    }

    @Test
    public void unknownDeviceValuesChangeNothing() {
        assertEquals(120f, DynamicRefreshCeiling.ceiling(0f, 120f, true, 120f, 0f, 144f), D);
        assertEquals(120f, DynamicRefreshCeiling.ceiling(0f, 120f, true, 120f, 120f, 0f), D);
    }

    @Test
    public void panelNoFasterThanTheCeilingChangesNothing() {
        assertEquals(120f, DynamicRefreshCeiling.ceiling(0f, 120f, true, 120f, 120f, 120f), D);
    }
}
