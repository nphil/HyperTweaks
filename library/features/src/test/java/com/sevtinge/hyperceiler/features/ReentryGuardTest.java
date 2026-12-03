package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReentryGuardTest {
    @Test
    public void callMadeWhileRunningIsDroppedNotNested() {
        ReentryGuard guard = new ReentryGuard();
        int[] runs = {0};
        boolean[] inner = {true};
        assertTrue(guard.run(() -> {
            runs[0]++;
            // The filter's own setVisible(false) raises the same change notification.
            inner[0] = guard.run(() -> runs[0]++);
        }));
        assertFalse(inner[0]);
        assertEquals(1, runs[0]);
    }

    @Test
    public void laterChangesRunAgain() {
        ReentryGuard guard = new ReentryGuard();
        int[] runs = {0};
        assertTrue(guard.run(() -> runs[0]++));
        assertTrue(guard.run(() -> runs[0]++));
        assertEquals(2, runs[0]);
    }

    @Test
    public void aFailedRunDoesNotLockTheGuard() {
        ReentryGuard guard = new ReentryGuard();
        try {
            guard.run(() -> {
                throw new IllegalStateException("boom");
            });
        } catch (IllegalStateException expected) {
            // the guard must be free again
        }
        assertTrue(guard.run(() -> { }));
    }
}
