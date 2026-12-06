package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DndEffectsTest {
    @Test
    public void ignoringDndClearsOnlyTheLightsBit() {
        int suppressed = 8 | 16 | 128 | 1;
        assertEquals(16 | 128 | 1, DndEffects.forLightCheck(suppressed, true));
    }

    @Test
    public void notIgnoringDndLeavesTheBitsAlone() {
        assertEquals(8 | 4, DndEffects.forLightCheck(8 | 4, false));
    }

    @Test
    public void noBitsStaysNoBits() {
        assertEquals(0, DndEffects.forLightCheck(0, true));
    }
}
