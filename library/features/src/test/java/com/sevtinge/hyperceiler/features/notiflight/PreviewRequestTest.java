package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PreviewRequestTest {
    private static final long NOW = 1_000_000_000L;

    @Test
    public void aFreshRequestIsShownForTheEffectsLengthOrTenSeconds() {
        LedEffect blink = LedEffect.blink(0xFF0000, 500, 2000);
        PreviewRequest r = PreviewRequest.parse((NOW - 200) + "|" + blink.serialize(), NOW);
        assertNotNull(r);
        assertEquals(PreviewRequest.FOREVER_MS, r.lengthMs);
        assertEquals(blink, r.effect);
    }

    @Test
    public void stopStaleAndBrokenRequestsShowNothing() {
        String fx = LedEffect.solid(0x00FF00).serialize();
        assertNull(PreviewRequest.parse(NOW + "|", NOW));
        assertNull(PreviewRequest.parse(null, NOW));
        assertNull(PreviewRequest.parse("nonsense", NOW));
        assertNull(PreviewRequest.parse("x|" + fx, NOW));
        assertNull(PreviewRequest.parse((NOW - PreviewRequest.FRESH_MS - 1) + "|" + fx, NOW));
    }

    @Test
    public void aSmallClockDifferenceBetweenTheAppAndTheSystemDoesNotDropIt() {
        String fx = LedEffect.solid(0x00FF00).serialize();
        PreviewRequest r = PreviewRequest.parse((NOW + 3000) + "|" + fx, NOW);
        assertNotNull(r);
        assertTrue(r.lengthMs > 0);
    }
}
