package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class LookGuardClearTest {
    private int pid = 100;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void idleBeforeAnyFrameDoesNotClear() {
        LookGuardClear c = new LookGuardClear();
        assertFalse(c.onIdle());
        assertFalse(c.onFrameDrawn());
        assertTrue(c.onIdle());
    }

    @Test
    public void aFrameAloneDoesNotClear() {
        LookGuardClear c = new LookGuardClear();
        assertFalse(c.onFrameDrawn());
    }

    @Test
    public void theTimeoutClearsAProcessWithoutAWindowOnce() {
        LookGuardClear c = new LookGuardClear();
        assertTrue(c.onTimeout());
        assertFalse(c.onTimeout());
        c.onFrameDrawn();
        assertFalse(c.onIdle());
    }

    @Test
    public void quickRestartsThatReachFirstFrameAndIdleNeverTrip() throws Exception {
        Path dir = tmp.getRoot().toPath();
        for (int i = 0; i < 6; i++) {
            LookGuard g = new LookGuard(dir);
            assertTrue("start " + i, g.onStart(++pid, p -> true) == LookGuard.Outcome.APPLY);
            LookGuardClear c = new LookGuardClear();
            c.onFrameDrawn();
            if (c.onIdle()) {
                g.clear();
            }
        }
        assertFalse(new LookGuard(dir).isTripped());
    }

    @Test
    public void startsThatDieBeforeTheirFirstFrameStillTrip() throws Exception {
        Path dir = tmp.getRoot().toPath();
        new LookGuard(dir).onStart(++pid, p -> true);
        new LookGuard(dir).onStart(++pid, p -> true);
        assertTrue(new LookGuard(dir).onStart(++pid, p -> true) == LookGuard.Outcome.TRIPPED);
    }
}
