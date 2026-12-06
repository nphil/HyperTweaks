package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class BootGuardTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private BootGuard guard(Path dir) {
        return new BootGuard(dir);
    }

    @Test
    public void bootsThatFinishNeverTrip() throws IOException {
        Path dir = tmp.getRoot().toPath().resolve("g");
        BootGuard guard = guard(dir);
        for (int i = 0; i < 10; i++) {
            assertEquals(BootGuard.Outcome.LOAD, guard.onStart());
            guard.bootCompleted();
        }
        assertFalse(guard.isTripped());
    }

    @Test
    public void twoUnfinishedBootsStillLoadTheThirdTrips() throws IOException {
        BootGuard guard = guard(tmp.getRoot().toPath());
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart());
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart());
        assertFalse(guard.isTripped());
        assertEquals(BootGuard.Outcome.TRIPPED, guard.onStart());
        assertTrue(guard.isTripped());
    }

    @Test
    public void trippedStaysTrippedEvenAfterABootCompleted() throws IOException {
        BootGuard guard = guard(tmp.getRoot().toPath());
        for (int i = 0; i < 3; i++) {
            guard.onStart();
        }
        guard.bootCompleted();
        assertTrue(guard.isTripped());
        assertEquals(BootGuard.Outcome.TRIPPED, guard.onStart());
    }

    @Test
    public void rearmLoadsAgainAndStartsCountingFromZero() throws IOException {
        BootGuard guard = guard(tmp.getRoot().toPath());
        for (int i = 0; i < 3; i++) {
            guard.onStart();
        }
        guard.rearm();
        assertFalse(guard.isTripped());
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart());
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart());
        assertEquals(BootGuard.Outcome.TRIPPED, guard.onStart());
    }

    @Test
    public void completedBootBetweenFailuresResetsTheCount() throws IOException {
        BootGuard guard = guard(tmp.getRoot().toPath());
        guard.onStart();
        guard.onStart();
        guard.bootCompleted();
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart());
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart());
        assertFalse(guard.isTripped());
    }

    @Test
    public void damagedCounterCountsAsFreshStart() throws IOException {
        Path dir = tmp.getRoot().toPath();
        Files.writeString(dir.resolve(BootGuard.COUNTER_FILE), "garbage");
        assertEquals(BootGuard.Outcome.LOAD, guard(dir).onStart());
        assertEquals(1, Files.readAllLines(dir.resolve(BootGuard.COUNTER_FILE)).size());
    }

    @Test
    public void unfinishedBootsFurtherApartThanTheWindowDoNotAddUp() throws IOException {
        BootGuard guard = guard(tmp.getRoot().toPath());
        long t0 = 5_000_000;
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart(t0));
        // a power-off during boot, then a start long after: the first is too old to count
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart(t0 + GuardRule.WINDOW_MS + 1));
        assertEquals(BootGuard.Outcome.LOAD, guard.onStart(t0 + GuardRule.WINDOW_MS + 2));
        // now two unfinished boots are inside the window
        assertEquals(BootGuard.Outcome.TRIPPED, guard.onStart(t0 + GuardRule.WINDOW_MS + 3));
    }

    @Test
    public void aStartAfterBootCompletedLeavesNothingToCount() throws IOException {
        BootGuard guard = guard(tmp.getRoot().toPath());
        // system_server restarted many times after boot-complete (crash, kill): each boot finished before the next start
        for (int i = 0; i < 6; i++) {
            assertEquals(BootGuard.Outcome.LOAD, guard.onStart(1_000L + i));
            guard.bootCompleted();
        }
        assertFalse(guard.isTripped());
    }

    @Test
    public void shellCommandsPointAtTheMarkerAndCounter() {
        String rearm = BootGuard.rearmShellCommand();
        assertTrue(rearm.contains(BootGuard.DIR + "/" + BootGuard.TRIPPED_FILE));
        assertTrue(rearm.contains(BootGuard.DIR + "/" + BootGuard.COUNTER_FILE));
        assertTrue(BootGuard.trippedShellCommand().contains(BootGuard.TRIPPED_FILE));
    }
}
