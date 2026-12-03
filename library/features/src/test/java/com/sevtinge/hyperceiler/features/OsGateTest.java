package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OsGateTest {
    @Test
    public void insideTheVerifiedRangeHooksLoadWhateverTheSwitchSays() {
        OsGate.Decision off = OsGate.decide(36, 3.0f, false);
        OsGate.Decision on = OsGate.decide(36, 3.0f, true);
        assertTrue(off.load());
        assertNull(off.skipReason());
        assertTrue(on.load());
    }

    @Test
    public void outsideTheRangeNothingLoadsByDefault() {
        for (OsGate.Decision d : new OsGate.Decision[] {
            OsGate.decide(37, 4.0f, false),
            OsGate.decide(36, 2.0f, false),
            OsGate.decide(35, 3.0f, false),
            OsGate.decide(0, 0f, false)}) {
            assertFalse(d.load());
            assertEquals("os", d.skipReason());
        }
    }

    @Test
    public void outsideTheRangeTheSwitchLoadsHooks() {
        OsGate.Decision d = OsGate.decide(37, 4.0f, true);
        assertTrue(d.load());
        assertNull(d.skipReason());
    }
}
