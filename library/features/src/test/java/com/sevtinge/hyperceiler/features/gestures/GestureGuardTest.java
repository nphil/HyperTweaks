/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.gestures;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.sevtinge.hyperceiler.features.look.CrashWatch;
import com.sevtinge.hyperceiler.features.look.LookGuard;

import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class GestureGuardTest {
    private int pid = 100;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void twoStartsThatNeverSurvivedTripTheGesturesAtTheThirdStart() throws Exception {
        Path dir = tmp.getRoot().toPath();
        assertEquals(LookGuard.Outcome.APPLY, GestureGuard.processGuard(dir).onStart(++pid, p -> true));
        assertEquals(LookGuard.Outcome.APPLY, GestureGuard.processGuard(dir).onStart(++pid, p -> true));
        assertEquals(LookGuard.Outcome.TRIPPED, GestureGuard.processGuard(dir).onStart(++pid, p -> true));
        assertTrue(GestureGuard.processGuard(dir).isTripped());
    }

    @Test
    public void theGesturesAndTheLookKeepSeparateMarkersInOneFolder() throws Exception {
        Path dir = tmp.getRoot().toPath();
        for (int i = 0; i < 3; i++) GestureGuard.processGuard(dir).onStart(++pid, p -> true);
        assertTrue(GestureGuard.processGuard(dir).isTripped());
        assertFalse(new LookGuard(dir).isTripped());
        // the look starting fine does not clear the gestures' count, nor the other way round
        new LookGuard(dir).clear();
        assertTrue(GestureGuard.processGuard(dir).isTripped());
    }

    @Test
    public void aSurvivedStartClearsTheCountAndRearmClearsTheMarker() throws Exception {
        Path dir = tmp.getRoot().toPath();
        for (int i = 0; i < 4; i++) {
            LookGuard g = GestureGuard.processGuard(dir);
            assertEquals(LookGuard.Outcome.APPLY, g.onStart(++pid, p -> true));
            g.clear();
        }
        for (int i = 0; i < 3; i++) GestureGuard.processGuard(dir).onStart(++pid, p -> true);
        LookGuard g = GestureGuard.processGuard(dir);
        assertTrue(g.isTripped());
        g.rearm();
        assertFalse(g.isTripped());
        assertEquals(LookGuard.Outcome.APPLY, g.onStart(++pid, p -> true));
    }

    @Test
    public void theSystemWatcherTripsOnTheSecondCrashAndKeepsItsOwnList() {
        Path dir = tmp.getRoot().toPath();
        CrashWatch gestures = GestureGuard.watcher(dir);
        assertFalse(gestures.onReport("com.miui.home", "crash:1", 1_000, true));
        assertTrue(gestures.onReport("com.miui.home", "crash:2", 2_000, true));
        // the look's list is a different file: one crash there does not count towards the gestures
        assertFalse(new CrashWatch(dir).onReport("com.miui.home", "crash:3", 3_000, true));
        // a crash with the gestures all off counts for nothing
        assertFalse(GestureGuard.watcher(tmp.getRoot().toPath().resolve("x")).onReport("app.lawnchair", "crash:4", 1, false));
    }

    @Test
    public void theMarkerAndTheRearmCoverEveryGestureProcess() {
        String trippedCheck = GestureGuard.trippedShellCommand();
        String rearm = GestureGuard.rearmShellCommand();
        assertTrue(rearm.startsWith("setprop " + GestureGuard.TRIP_PROPERTY));
        for (String pkg : new String[]{"com.miui.home", "com.mi.android.globallauncher", "ginlemon.flowerfree", "app.lawnchair"}) {
            String dir = "/data/user_de/0/" + pkg + "/files";
            assertTrue(trippedCheck.contains(dir + "/" + GestureGuard.TRIPPED_FILE));
            assertTrue(rearm.contains(dir + "/" + GestureGuard.TRIPPED_FILE));
            assertTrue(rearm.contains(dir + "/" + GestureGuard.COUNTER_FILE));
        }
    }

    @Test
    public void theTripPropertyFitsAndNamesAllPackages() {
        String all = CrashWatch.addTripped(CrashWatch.addTripped(CrashWatch.addTripped(
            CrashWatch.addTripped("", "com.miui.home"), "com.mi.android.globallauncher"), "ginlemon.flowerfree"), "app.lawnchair");
        assertTrue("an Android property value holds at most 91 characters: " + all.length(), all.length() <= 91);
        assertTrue(CrashWatch.isTripped(all, "ginlemon.flowerfree"));
    }
}
