package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BrightnessTest {
    @Test
    public void theSliderIsClamped() {
        assertEquals(0.05f, Brightness.percent(0), 1e-4f);
        assertEquals(1f, Brightness.percent(500), 1e-4f);
        assertEquals(0.4f, Brightness.percent(40), 1e-4f);
    }

    @Test
    public void nightDimmingCrossesMidnightWithSoftEnds() {
        // 22:00 to 07:00 at 30 %
        assertEquals(1f, Brightness.night(12 * 60, 22, 7, 30), 1e-4f);
        assertEquals(0.3f, Brightness.night(2 * 60, 22, 7, 30), 1e-4f);
        assertEquals(0.3f, Brightness.night(23 * 60, 22, 7, 30), 1e-4f);
        float start = Brightness.night(22 * 60 + 10, 22, 7, 30);
        assertTrue(start > 0.3f && start < 1f);
        float end = Brightness.night(6 * 60 + 50, 22, 7, 30);
        assertTrue(end > 0.3f && end < 1f);
        assertEquals(1f, Brightness.night(7 * 60, 22, 7, 30), 1e-4f);
    }

    @Test
    public void nightDimmingWithinOneDayAndWhenStartEqualsEnd() {
        assertEquals(0.5f, Brightness.night(13 * 60, 12, 14, 50), 1e-4f);
        assertEquals(1f, Brightness.night(15 * 60, 12, 14, 50), 1e-4f);
        assertEquals(1f, Brightness.night(3 * 60, 5, 5, 50), 1e-4f);
    }

    @Test
    public void aDarkRoomDimsAndABrightOneDoesNot() {
        assertEquals(Brightness.DARK_FACTOR, Brightness.ambient(0f), 1e-4f);
        assertEquals(Brightness.DARK_FACTOR, Brightness.ambient(Float.NaN), 1e-4f);
        assertEquals(1f, Brightness.ambient(5000f), 1e-4f);
        float last = 0f;
        for (float lux = 1; lux < 600; lux *= 1.3f) {
            float f = Brightness.ambient(lux);
            assertTrue(f >= last - 1e-5f && f >= Brightness.DARK_FACTOR && f <= 1f);
            last = f;
        }
    }
}
