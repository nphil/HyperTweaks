package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class LookGuardTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void startsThatNeverGetClearedTripTheGuardAtTheThirdStart() throws Exception {
        Path dir = tmp.getRoot().toPath();
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart());
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart());
        assertEquals(LookGuard.Outcome.TRIPPED, new LookGuard(dir).onStart());
        assertTrue(new LookGuard(dir).isTripped());
        // stays tripped
        assertEquals(LookGuard.Outcome.TRIPPED, new LookGuard(dir).onStart());
    }

    @Test
    public void aClearedStartLeavesNoCount() throws Exception {
        Path dir = tmp.getRoot().toPath();
        for (int i = 0; i < 5; i++) {
            LookGuard g = new LookGuard(dir);
            assertEquals(LookGuard.Outcome.APPLY, g.onStart());
            g.clear();
        }
        assertFalse(new LookGuard(dir).isTripped());
    }

    @Test
    public void rearmClearsTheMarkerAndTheCounter() throws Exception {
        Path dir = tmp.getRoot().toPath();
        new LookGuard(dir).onStart();
        new LookGuard(dir).onStart();
        new LookGuard(dir).onStart();
        LookGuard g = new LookGuard(dir);
        assertTrue(g.isTripped());
        g.rearm();
        assertFalse(g.isTripped());
        assertEquals(LookGuard.Outcome.APPLY, g.onStart());
    }

    @Test
    public void aDamagedCounterCountsAsFresh() throws Exception {
        Path dir = tmp.getRoot().toPath();
        Files.writeString(dir.resolve(LookGuard.COUNTER_FILE), "garbage");
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart());
    }

    @Test
    public void rearmShellCommandNamesBothFiles() {
        String c = LookGuard.rearmShellCommand("/data/user_de/0/com.android.settings/files");
        assertTrue(c.contains(LookGuard.COUNTER_FILE) && c.contains(LookGuard.TRIPPED_FILE));
    }
}
