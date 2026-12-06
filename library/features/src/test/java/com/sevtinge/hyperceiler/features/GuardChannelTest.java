/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.sevtinge.hyperceiler.features.gestures.GestureGuard;
import com.sevtinge.hyperceiler.features.look.LookGuard;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class GuardChannelTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static final String HOME = "com.miui.home";
    private static final String SETTINGS = "com.android.settings";

    @Test
    public void aStoredTripShowsOnlyItsOwnGuardAsTripped() {
        Map<String, Object> stored = new HashMap<>();
        assertFalse(GuardChannel.isTripped(stored, GuardChannel.GESTURES));
        stored.put(GuardChannel.stateKey(GuardChannel.GESTURES, HOME), GuardChannel.storedReason("tripped:in-process"));
        assertTrue(GuardChannel.isTripped(stored, GuardChannel.GESTURES));
        assertFalse(GuardChannel.isTripped(stored, GuardChannel.LOOK));
        assertEquals(List.of("tripped.gestures." + HOME), GuardChannel.storedKeys(stored, GuardChannel.GESTURES));
    }

    @Test
    public void onlySystemServerOrThePackageItselfMayReportItsTrip() {
        assertTrue(GuardChannel.acceptReport(GuardChannel.GESTURES, HOME, 10123, List.of(HOME)));
        assertTrue(GuardChannel.acceptReport(GuardChannel.GESTURES, HOME, GuardChannel.SYSTEM_UID, List.of("android")));
        assertFalse(GuardChannel.acceptReport(GuardChannel.GESTURES, HOME, 10200, List.of("some.other.app")));
        assertFalse(GuardChannel.acceptReport(GuardChannel.GESTURES, HOME, 10123, null));
    }

    @Test
    public void aReportNamesAGuardAndAPackageThatGuardWatches() {
        assertFalse(GuardChannel.acceptReport("other", HOME, GuardChannel.SYSTEM_UID, List.of()));
        assertFalse(GuardChannel.acceptReport(GuardChannel.GESTURES, SETTINGS, GuardChannel.SYSTEM_UID, List.of()));
        assertFalse(GuardChannel.acceptReport(GuardChannel.GESTURES, null, GuardChannel.SYSTEM_UID, List.of()));
        assertTrue(GuardChannel.acceptReport(GuardChannel.LOOK, SETTINGS, 10050, List.of(SETTINGS)));
    }

    @Test
    public void aStoredReasonIsShortAndNeverEmpty() {
        assertEquals("tripped", GuardChannel.storedReason(null));
        assertEquals("tripped", GuardChannel.storedReason("  "));
        assertEquals(80, GuardChannel.storedReason("x".repeat(500)).length());
    }

    @Test
    public void aReArmClearsTheMarkersOnceAndOnlyWhenNewer() throws Exception {
        Path dir = tmp.getRoot().toPath();
        for (int i = 0; i < 3; i++) GestureGuard.processGuard(dir).onStart(100 + i, p -> true);
        assertTrue(GestureGuard.processGuard(dir).isTripped());

        assertFalse("no re-arm requested yet", GuardChannel.consumeRearm(dir, GuardChannel.GESTURES, 0, () -> {
            throw new AssertionError("must not clear");
        }));
        assertTrue(GestureGuard.processGuard(dir).isTripped());

        assertTrue(GuardChannel.consumeRearm(dir, GuardChannel.GESTURES, 5000, () -> GestureGuard.processGuard(dir).rearm()));
        assertFalse(GestureGuard.processGuard(dir).isTripped());

        // the same request seen again does nothing: a later trip survives until the user re-arms again
        for (int i = 0; i < 3; i++) GestureGuard.processGuard(dir).onStart(100 + i, p -> true);
        assertFalse(GuardChannel.consumeRearm(dir, GuardChannel.GESTURES, 5000, () -> {
            throw new AssertionError("must not clear twice");
        }));
        assertTrue(GestureGuard.processGuard(dir).isTripped());
        assertTrue(GuardChannel.consumeRearm(dir, GuardChannel.GESTURES, 6000, () -> GestureGuard.processGuard(dir).rearm()));
        assertFalse(GestureGuard.processGuard(dir).isTripped());
    }

    @Test
    public void aReArmOfOneGuardLeavesTheOtherAlone() throws Exception {
        Path dir = tmp.getRoot().toPath();
        for (int i = 0; i < 3; i++) new LookGuard(dir).onStart(100 + i, p -> true);
        assertTrue(GuardChannel.consumeRearm(dir, GuardChannel.GESTURES, 5000, () -> GestureGuard.processGuard(dir).rearm()));
        assertTrue(new LookGuard(dir).isTripped());
        assertTrue(Files.exists(dir.resolve("gestures-rearm-seen")));
        assertFalse(Files.exists(dir.resolve("look-rearm-seen")));
    }
}
