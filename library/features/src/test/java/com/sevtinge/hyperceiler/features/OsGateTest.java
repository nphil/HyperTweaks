package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OsGateTest {
    @Test
    public void insideTheVerifiedRangeHooksLoadWhateverTheSwitchSays() {
        OsGate.Decision off = OsGate.decide(36, "OS3.0.304.0.WPYMIXM", false);
        OsGate.Decision on = OsGate.decide(36, "OS3.0.304.0.WPYMIXM", true);
        assertTrue(off.load());
        assertNull(off.skipReason());
        assertTrue(on.load());
    }

    @Test
    public void outsideTheRangeNothingLoadsByDefault() {
        for (OsGate.Decision d : new OsGate.Decision[] {
            OsGate.decide(37, "OS4.0.1.0.XYZ", false),
            OsGate.decide(36, "OS2.0.5.0", false),
            OsGate.decide(35, "OS3.0.1.0", false),
            OsGate.decide(0, "", false)}) {
            assertFalse(d.load());
            assertEquals("os", d.skipReason());
        }
    }

    @Test
    public void newerMinorVersionIsUnverified() {
        assertFalse(OsGate.decide(36, "OS3.1.2.0.WPYMIXM", false).load());
        assertFalse(OsGate.decide(36, "OS3.10.0.0", false).load());
    }

    @Test
    public void unreadableVersionIsUnverified() {
        assertFalse(OsGate.decide(36, null, false).load());
        assertFalse(OsGate.decide(36, "garbage", false).load());
        assertFalse(OsGate.decide(36, "OS.0.1", false).load());
        assertEquals(0f, OsSupport.parseHyperOs("99999999999.1.1"), 0f);
    }

    @Test
    public void parsesMajorAndMinor() {
        assertEquals(3.0f, OsSupport.parseHyperOs("OS3.0.304.0.WPYMIXM"), 0.001f);
        assertEquals(3.1f, OsSupport.parseHyperOs("OS3.1.1.0"), 0.001f);
        assertEquals(3.0f, OsSupport.parseHyperOs("3.0"), 0.001f);
    }

    @Test
    public void outsideTheRangeTheSwitchLoadsHooks() {
        OsGate.Decision d = OsGate.decide(37, "OS4.0.1.0.XYZ", true);
        assertTrue(d.load());
        assertNull(d.skipReason());
    }
}
