package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.sevtinge.hyperceiler.features.GuardRule;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class LookGuardTest {
    private int pid = 100;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void startsThatNeverGetClearedTripTheGuardAtTheThirdStart() throws Exception {
        Path dir = tmp.getRoot().toPath();
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(++pid, p -> true));
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(++pid, p -> true));
        assertEquals(LookGuard.Outcome.TRIPPED, new LookGuard(dir).onStart(++pid, p -> true));
        assertTrue(new LookGuard(dir).isTripped());
        // stays tripped
        assertEquals(LookGuard.Outcome.TRIPPED, new LookGuard(dir).onStart(++pid, p -> true));
    }

    @Test
    public void aClearedStartLeavesNoCount() throws Exception {
        Path dir = tmp.getRoot().toPath();
        for (int i = 0; i < 5; i++) {
            LookGuard g = new LookGuard(dir);
            assertEquals(LookGuard.Outcome.APPLY, g.onStart(++pid, p -> true));
            g.clear();
        }
        assertFalse(new LookGuard(dir).isTripped());
    }

    @Test
    public void rearmClearsTheMarkerAndTheCounter() throws Exception {
        Path dir = tmp.getRoot().toPath();
        new LookGuard(dir).onStart(++pid, p -> true);
        new LookGuard(dir).onStart(++pid, p -> true);
        new LookGuard(dir).onStart(++pid, p -> true);
        LookGuard g = new LookGuard(dir);
        assertTrue(g.isTripped());
        g.rearm();
        assertFalse(g.isTripped());
        assertEquals(LookGuard.Outcome.APPLY, g.onStart(++pid, p -> true));
    }

    @Test
    public void aDamagedCounterCountsAsFresh() throws Exception {
        Path dir = tmp.getRoot().toPath();
        Files.writeString(dir.resolve(LookGuard.COUNTER_FILE), "garbage");
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(++pid, p -> true));
    }

    @Test
    public void rearmShellCommandNamesBothFiles() {
        String c = LookGuard.rearmShellCommand("/data/user_de/0/com.android.settings/files");
        assertTrue(c.contains(LookGuard.COUNTER_FILE) && c.contains(LookGuard.TRIPPED_FILE));
    }

    @Test
    public void startsEndedByTheUserOrTheSystemNeverTrip() throws Exception {
        Path dir = tmp.getRoot().toPath();
        // force-stop (USER_REQUESTED 10), low memory (3), kill by system (13), a pid with no exit record at all
        java.util.Map<Integer, Integer> exits = java.util.Map.of(101, 10, 102, 3, 103, 13, 104, 10, 105, 10);
        java.util.function.IntPredicate judge = p -> exits.containsKey(p) && GuardRule.countsAsExit(exits.get(p));
        for (int p = 101; p <= 106; p++) {
            assertEquals("start " + p, LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(p, judge));
        }
        assertFalse(new LookGuard(dir).isTripped());
    }

    @Test
    public void twoStartsThatReallyCrashedTripAtTheThirdStart() throws Exception {
        Path dir = tmp.getRoot().toPath();
        java.util.Map<Integer, Integer> exits = java.util.Map.of(101, 4, 102, 10, 103, 5, 104, 6);
        java.util.function.IntPredicate judge = p -> exits.containsKey(p) && GuardRule.countsAsExit(exits.get(p));
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(101, judge));
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(102, judge));
        // 101 crashed, 102 was force-stopped: one failure so far
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(103, judge));
        // 101 and 103 crashed
        assertEquals(LookGuard.Outcome.TRIPPED, new LookGuard(dir).onStart(104, judge));
        assertTrue(new LookGuard(dir).isTripped());
    }

    @Test
    public void failuresFurtherApartThanTheWindowDoNotAddUp() throws Exception {
        Path dir = tmp.getRoot().toPath();
        long t0 = 1_000_000;
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(101, t0, p -> true));
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(102, t0 + GuardRule.WINDOW_MS - 1, p -> true));
        // 101 is now older than ten minutes: one failure in the window, not two
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(103, t0 + GuardRule.WINDOW_MS + 1, p -> true));
        // 102 and 103 are both inside it
        assertEquals(LookGuard.Outcome.TRIPPED, new LookGuard(dir).onStart(104, t0 + GuardRule.WINDOW_MS + 2, p -> true));
    }

    @Test
    public void theOlderPidOnlyRecordFromEarlierBuildsNamesNoStart() throws Exception {
        Path dir = tmp.getRoot().toPath();
        Files.writeString(dir.resolve(LookGuard.COUNTER_FILE), "101\n102\n");
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(103, p -> true));
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(104, p -> true));
    }
}
