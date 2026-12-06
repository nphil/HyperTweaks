package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.sevtinge.hyperceiler.features.gestures.GestureGuard;
import com.sevtinge.hyperceiler.features.look.CrashWatch;
import com.sevtinge.hyperceiler.features.look.LookGuard;

import java.nio.file.Path;
import java.util.Map;
import java.util.function.IntPredicate;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** The shared rule, fed the exit records seen on the tablet, and every guard that uses it. */
public class GuardRuleTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void onlyRealFailuresCountAsExits() {
        // reason=4 APP CRASH(EXCEPTION), 5 APP CRASH(NATIVE), 6 ANR, 7 INITIALIZATION FAILURE
        assertTrue(GuardRule.countsAsExit(4));
        assertTrue(GuardRule.countsAsExit(5));
        assertTrue(GuardRule.countsAsExit(6));
        assertTrue(GuardRule.countsAsExit(7));
    }

    @Test
    public void killsByTheSystemTheUserAndTheFreezerNeverCount() {
        assertFalse("3 LOW_MEMORY", GuardRule.countsAsExit(3));
        assertFalse("10 USER REQUESTED / FORCE STOP", GuardRule.countsAsExit(10));
        // 13 OTHER KILLS BY SYSTEM, with normal_mem_pressure or KILL PID as its description: judged by the reason alone
        assertFalse("13 OTHER", GuardRule.countsAsExit(13));
        assertFalse("0 UNKNOWN", GuardRule.countsAsExit(0));
        assertFalse("1 EXIT_SELF", GuardRule.countsAsExit(1));
        assertFalse("2 SIGNALED", GuardRule.countsAsExit(2));
        assertFalse("8 PERMISSION CHANGE", GuardRule.countsAsExit(8));
        assertFalse("9 EXCESSIVE RESOURCE USAGE", GuardRule.countsAsExit(9));
        assertFalse("11 USER STOPPED", GuardRule.countsAsExit(11));
        assertFalse("12 DEPENDENCY DIED", GuardRule.countsAsExit(12));
        assertFalse("14 FREEZER", GuardRule.countsAsExit(14));
        assertFalse("15 PACKAGE UPDATED", GuardRule.countsAsExit(15));
    }

    @Test
    public void twoFailuresWithinTenMinutesTripAndOnlyThen() {
        assertEquals(2, GuardRule.TRIP_COUNT);
        assertEquals(10 * 60_000L, GuardRule.WINDOW_MS);
        assertFalse(GuardRule.trips(1));
        assertTrue(GuardRule.trips(2));
        assertTrue(GuardRule.inWindow(1_000, 1_000 + GuardRule.WINDOW_MS));
        assertFalse(GuardRule.inWindow(1_000, 1_000 + GuardRule.WINDOW_MS + 1));
        assertTrue("a clock that moved back counts as recent", GuardRule.inWindow(9_000, 1_000));
    }

    @Test
    public void aWindowlessProcessBelongsToItsPackage() {
        assertEquals("com.android.settings", GuardRule.packageOf("com.android.settings:remote"));
        assertEquals("com.android.settings", GuardRule.packageOf("com.android.settings"));
    }

    @Test
    public void theLookAndTheGesturesGuardCountTheSameExits() throws Exception {
        // pids left uncleared: 101 force stop, 102 low memory, 103 and 108 system kills, 104 force stop, 105 crash, 106 native crash
        Map<Integer, Integer> exits = Map.of(101, 10, 102, 3, 103, 13, 104, 10, 105, 4, 106, 5);
        IntPredicate judge = p -> exits.containsKey(p) && GuardRule.countsAsExit(exits.get(p));
        Path look = tmp.newFolder("look").toPath();
        Path gestures = tmp.newFolder("gestures").toPath();
        for (int p = 101; p <= 104; p++) {
            assertEquals(LookGuard.Outcome.APPLY, new LookGuard(look).onStart(p, 1_000 + p, judge));
            assertEquals(LookGuard.Outcome.APPLY, GestureGuard.processGuard(gestures).onStart(p, 1_000 + p, judge));
        }
        // 105 starts after the force stop 104; 106 sees the crash 105 (one failure); 107 sees the crash 105 and the native crash 106
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(look).onStart(105, 1_105, judge));
        assertEquals(LookGuard.Outcome.APPLY, new LookGuard(look).onStart(106, 1_106, judge));
        assertEquals(LookGuard.Outcome.TRIPPED, new LookGuard(look).onStart(107, 1_107, judge));
        assertEquals(LookGuard.Outcome.APPLY, GestureGuard.processGuard(gestures).onStart(105, 1_105, judge));
        assertEquals(LookGuard.Outcome.APPLY, GestureGuard.processGuard(gestures).onStart(106, 1_106, judge));
        assertEquals(LookGuard.Outcome.TRIPPED, GestureGuard.processGuard(gestures).onStart(107, 1_107, judge));
    }

    @Test
    public void systemKillsOfTheWindowlessProcessNeverTripButItsCrashesDo() throws Exception {
        // com.android.settings:remote killed by the system again and again: the exit judge says no, so no start counts
        Path dir = tmp.getRoot().toPath();
        IntPredicate judge = p -> GuardRule.countsAsExit(13);
        for (int p = 200; p < 215; p++) {
            assertEquals(LookGuard.Outcome.APPLY, new LookGuard(dir).onStart(p, 5_000 + p, judge));
        }
        // the system_server watcher: two real crashes of :remote within the window trip its package
        CrashWatch watch = new CrashWatch(tmp.newFolder("watch").toPath());
        assertFalse(watch.onReport("com.android.settings:remote", "crash:1", 1_000, true));
        assertTrue(watch.onReport("com.android.settings:remote", "crash:2", 2_000, true));
    }

    @Test
    public void theBootGuardTripsOnTwoBootsThatNeverFinishedAndOnNothingElse() throws Exception {
        BootGuard boot = new BootGuard(tmp.newFolder("boot").toPath());
        assertEquals(BootGuard.Outcome.LOAD, boot.onStart(1_000));
        assertEquals(BootGuard.Outcome.LOAD, boot.onStart(2_000));
        assertEquals(BootGuard.Outcome.TRIPPED, boot.onStart(3_000));
    }
}
