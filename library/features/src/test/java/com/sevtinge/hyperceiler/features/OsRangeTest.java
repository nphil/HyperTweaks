package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OsRangeTest {
    @Test
    public void anyContainsEverythingIncludingUnknown() {
        assertTrue(OsRange.ANY.contains(0f));
        assertTrue(OsRange.ANY.contains(99f));
        assertEquals("any HyperOS", OsRange.ANY.describe());
    }

    @Test
    public void boundsAreInclusive() {
        OsRange r = new OsRange(3f, 4f);
        assertTrue(r.contains(3f));
        assertTrue(r.contains(4f));
        assertFalse(r.contains(2.9f));
        assertFalse(r.contains(4.1f));
        assertEquals("HyperOS 3 to 4", r.describe());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvertedRange() {
        new OsRange(4f, 3f);
    }
}
