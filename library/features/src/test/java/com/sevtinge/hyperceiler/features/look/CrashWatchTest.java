package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CrashWatchTest {
    private static final String SETTINGS = "com.android.settings";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void twoReportsWithinTenMinutesTrip() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, 1_000, true));
        assertTrue(w.onReport(SETTINGS, 1_000 + 9 * 60_000, true));
    }

    @Test
    public void reportsFurtherApartDoNotTrip() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, 1_000, true));
        assertFalse(w.onReport(SETTINGS, 1_000 + CrashWatch.WINDOW_MS + 1, true));
    }

    @Test
    public void nothingTripsWhileTheLookIsOffForThatPackage() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, 1_000, false));
        assertFalse(w.onReport(SETTINGS, 2_000, false));
        assertFalse(w.onReport(SETTINGS, 3_000, true));
    }

    @Test
    public void packagesAreCountedSeparately() {
        CrashWatch w = new CrashWatch(tmp.getRoot().toPath());
        assertFalse(w.onReport(SETTINGS, 1_000, true));
        assertFalse(w.onReport("com.android.systemui", 2_000, true));
        assertTrue(w.onReport(SETTINGS, 3_000, true));
    }

    @Test
    public void reportsSurviveARestartOfTheWatcher() {
        Path dir = tmp.getRoot().toPath();
        assertFalse(new CrashWatch(dir).onReport(SETTINGS, 1_000, true));
        assertTrue(new CrashWatch(dir).onReport(SETTINGS, 5_000, true));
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
}
