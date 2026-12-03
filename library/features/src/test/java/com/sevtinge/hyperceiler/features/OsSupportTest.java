package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OsSupportTest {
    @Test
    public void verifiedBuildIsRecognised() {
        assertTrue(OsSupport.isVerified(36, 3.0f));
    }

    @Test
    public void anyOtherOsIsUnverified() {
        assertFalse(OsSupport.isVerified(35, 3.0f));
        assertFalse(OsSupport.isVerified(36, 2.0f));
        assertFalse(OsSupport.isVerified(36, 3.3f));
        assertFalse(OsSupport.isVerified(37, 4.0f));
        assertFalse(OsSupport.isVerified(0, 0f));
    }

    @Test
    public void tableIsNotEmptyAndHasNoDuplicates() {
        assertFalse(OsSupport.verified().isEmpty());
        assertEquals(OsSupport.verified().size(), OsSupport.verified().stream().distinct().count());
    }
}
