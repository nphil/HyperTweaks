package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.sevtinge.hyperceiler.features.GuardRule;

import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CrashWatchTest {
    private static final String SETTINGS = "com.android.settings";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void twoIncidentsWithinTenMinutesTrip() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000, true));
        assertTrue(w.onReport(SETTINGS, "crash:2", 1_000 + 9 * 60_000, true));
    }

    @Test
    public void incidentsFurtherApartDoNotTrip() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000, true));
        assertFalse(w.onReport(SETTINGS, "crash:2", 1_000 + GuardRule.WINDOW_MS + 1, true));
    }

    @Test
    public void nothingTripsWhileTheLookIsOffForThatPackage() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000, false));
        assertFalse(w.onReport(SETTINGS, "crash:2", 2_000, false));
        assertFalse(w.onReport(SETTINGS, "crash:3", 3_000, true));
    }

    @Test
    public void oneIncidentReportedTwiceCountsOnceHoweverFarApart() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000, true));
        // the tombstone of the same crash, filed minutes later
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000 + 9 * 60_000, true));
        assertTrue(w.onReport(SETTINGS, "crash:2", 1_000 + 9 * 60_000 + 1, true));
    }

    @Test
    public void twoDistinctCrashesSecondsApartCountTwice() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000, true));
        assertTrue(w.onReport(SETTINGS, "crash:2", 2_000, true));
    }

    @Test
    public void aLateDuplicateOfTheIncidentThatTrippedDoesNotCountAgain() {
        Path dir = tmp.getRoot().toPath();
        CrashWatch w = new CrashWatch(dir);
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000, true));
        assertTrue(w.onReport(SETTINGS, "crash:2", 2_000, true));
        assertFalse(new CrashWatch(dir).onReport(SETTINGS, "crash:2", 3_000, true));
        assertFalse(new CrashWatch(dir).onReport(SETTINGS, "crash:1", 4_000, true));
    }

    @Test
    public void reportsWithoutAnIncidentAlwaysCount() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, null, 1_000, true));
        assertTrue(w.onReport(SETTINGS, null, 1_000, true));
    }

    @Test
    public void packagesAreCountedSeparately() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000, true));
        assertFalse(w.onReport("com.android.systemui", "crash:2", 2_000, true));
        assertTrue(w.onReport(SETTINGS, "crash:3", 10_000, true));
    }

    @Test
    public void reportsSurviveARestartOfTheWatcher() {
        Path dir = tmp.getRoot().toPath();
        assertFalse(new CrashWatch(dir).onReport(SETTINGS, "crash:1", 1_000, true));
        assertTrue(new CrashWatch(dir).onReport(SETTINGS, "crash:2", 10_000, true));
    }

    @Test
    public void aNativeCrashAndItsTombstoneNameTheSameIncident() {
        String report = CrashWatch.incidentOfReport("system_app_native_crash",
            "Process: com.android.settings\nPID: 8960\nFlags: 0x1\nTimestamp: 2026-12-04 15:29:12.411-0500\n");
        String tombstone = CrashWatch.incidentOfReport("SYSTEM_TOMBSTONE",
            "Timestamp: 2026-12-04 15:29:10.039-0500\nProcess uptime: 38s\nCmdline: com.android.settings\npid: 8960, tid: 8960, name: x  >>> com.android.settings <<<\n");
        assertEquals("crash:8960", report);
        assertEquals(report, tombstone);
        assertNotEquals(report, CrashWatch.incidentOfReport("SYSTEM_TOMBSTONE", "pid: 8961, tid: 1, name: x  >>> a <<<\n"));
    }

    @Test
    public void anAnrIsNamedByProcessAndTime() {
        assertEquals("anr:77:2026-12-04T15:29:12.4-0500",
            CrashWatch.incidentOfReport("data_app_anr", "Process: p\nPID: 77\nTimestamp: 2026-12-04 15:29:12.4-0500\n"));
        assertEquals("anr:77", CrashWatch.incidentOfReport("data_app_anr", "Process: p\nPID: 77\n"));
        assertNull(CrashWatch.incidentOfReport("data_app_anr", "Process: p\n"));
        assertNull(CrashWatch.incidentOfReport("data_app_crash", "PID: 5\n"));
    }

    @Test
    public void tripListRoundTrip() {
        String p = CrashWatch.addTripped("", SETTINGS);
        p = CrashWatch.addTripped(p, "com.android.systemui");
        p = CrashWatch.addTripped(p, SETTINGS);
        assertEquals("com.android.settings,com.android.systemui", p);
        assertTrue(CrashWatch.isTripped(p, SETTINGS));
        assertFalse(CrashWatch.isTripped("", SETTINGS));
        assertFalse(CrashWatch.isTripped(null, SETTINGS));
    }

    @Test
    public void dropBoxEntriesNameTheProcessOfAnAnrOrNativeCrash() {
        assertEquals("com.android.settings",
            CrashWatch.packageOfReport("data_app_anr", "Process: com.android.settings\nFlags: 0x1\n"));
        assertEquals("com.android.settings",
            CrashWatch.packageOfReport("data_app_native_crash", "Build: x\nProcess: com.android.settings:remote\n"));
        assertEquals("com.android.settings",
            CrashWatch.packageOfReport("SYSTEM_TOMBSTONE", "pid: 1, tid: 2, name: Thread-3  >>> com.android.settings <<<\n"));
        assertNull(CrashWatch.packageOfReport("data_app_crash", "Process: com.android.settings\n"));
        assertNull(CrashWatch.packageOfReport("data_app_anr", "no header"));
        assertNull(CrashWatch.packageOfReport(null, "Process: a"));
    }

    @Test
    public void theWindowlessProcessAndTheMainProcessAreCountedApart() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, "crash:1", 1_000, true));
        assertFalse(w.onReport(SETTINGS + ":remote", "crash:2", 2_000, true));
        // one failure each: neither process is in a loop
        assertTrue(w.onReport(SETTINGS + ":remote", "crash:3", 3_000, true));
        assertEquals(SETTINGS, GuardRule.packageOf(SETTINGS + ":remote"));
        assertEquals(SETTINGS + ":remote", CrashWatch.processOfReport("data_app_native_crash", "Build: x\nProcess: com.android.settings:remote\n"));
    }
}
