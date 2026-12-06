package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KeyCentreTest {
    @Test
    public void aSmallNudgeIsTaken() {
        assertTrue(KeyCentre.plausible(-6f, 18f, 291, 174));
        assertTrue(KeyCentre.plausible(0f, 0f, 291, 174));
    }

    @Test
    public void aMoveReadFromAHalfMillionPixelLayoutIsRefused() {
        // what the tablet's digit view produced (move -524270,18 on a 291x174 key): blank keys
        assertFalse(KeyCentre.plausible(-524270f, 18f, 291, 174));
        assertFalse(KeyCentre.plausible(3f, 524288f, 291, 174));
    }

    @Test
    public void aMoveBeyondHalfTheKeyOrOnAnUnmeasuredKeyIsRefused() {
        assertFalse(KeyCentre.plausible(146f, 0f, 291, 174));
        assertFalse(KeyCentre.plausible(0f, -88f, 291, 174));
        assertFalse(KeyCentre.plausible(1f, 1f, 0, 174));
        assertFalse(KeyCentre.plausible(Float.NaN, 1f, 291, 174));
    }
}
