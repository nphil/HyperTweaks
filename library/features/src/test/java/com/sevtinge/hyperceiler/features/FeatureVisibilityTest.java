package com.sevtinge.hyperceiler.features;

import static com.sevtinge.hyperceiler.features.FeatureVisibility.State.DISABLED_OS;
import static com.sevtinge.hyperceiler.features.FeatureVisibility.State.HIDDEN;
import static com.sevtinge.hyperceiler.features.FeatureVisibility.State.VISIBLE;
import static org.junit.Assert.assertEquals;

import java.io.StringReader;
import org.junit.Test;

public class FeatureVisibilityTest {
    private static final String JSON = "{\"sections\":[{\"id\":\"s\",\"title\":\"t\",\"order\":1}],\"features\":["
        + "{\"id\":\"ver\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"kv\"],\"screen\":{\"xml\":\"x\"},\"status\":\"verified\"},"
        + "{\"id\":\"unt\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"ku\"],\"screen\":{\"xml\":\"x\"},\"status\":\"untested\"},"
        + "{\"id\":\"drp\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"kd\"],\"screen\":{\"xml\":\"x\"},\"status\":\"dropped\"},"
        + "{\"id\":\"brk\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"kb\"],\"screen\":{\"xml\":\"x\"},\"status\":\"broken\"},"
        + "{\"id\":\"utb\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"kt\"],\"screen\":{\"xml\":\"x\"},\"status\":\"untestable\"},"
        + "{\"id\":\"os4\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"ko\"],\"screen\":{\"xml\":\"x\"},\"status\":\"verified\",\"os\":{\"min\":4}},"
        + "{\"id\":\"req\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"kr\"],\"screen\":{\"xml\":\"x\"},\"status\":\"verified\",\"requires\":\"pkg.a\"},"
        + "{\"id\":\"app\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"ka\"],\"status\":\"untested\",\"surface\":\"app\"}]}";

    private static FeatureVisibility visibility(boolean showUntested, float os) {
        return visibility(showUntested, os, true);
    }

    private static FeatureVisibility visibility(boolean showUntested, float os, boolean pkgEnabled) {
        return new FeatureVisibility(FeatureRegistry.parse(new StringReader(JSON)), showUntested, os, p -> pkgEnabled);
    }

    @Test
    public void requiredPackageDisabledHidesAndEnabledShows() {
        assertEquals(HIDDEN, visibility(true, 3f, false).stateOfKey("kr"));
        assertEquals(VISIBLE, visibility(true, 3f, true).stateOfKey("kr"));
        assertEquals(VISIBLE, visibility(true, 3f, false).stateOfKey("kv"));
    }

    @Test
    public void untestedFollowsTheSwitch() {
        assertEquals(HIDDEN, visibility(false, 3f).stateOfKey("ku"));
        assertEquals(VISIBLE, visibility(true, 3f).stateOfKey("ku"));
    }

    @Test
    public void droppedAndUnlistedAreNeverVisible() {
        assertEquals(HIDDEN, visibility(true, 3f).stateOfKey("kd"));
        assertEquals(HIDDEN, visibility(true, 3f).stateOfKey("prefs_key_unlisted"));
    }

    @Test
    public void brokenIsNeverVisibleAndUntestableFollowsTheSwitch() {
        assertEquals(HIDDEN, visibility(true, 3f).stateOfKey("kb"));
        assertEquals(HIDDEN, visibility(false, 3f).stateOfKey("kt"));
        assertEquals(VISIBLE, visibility(true, 3f).stateOfKey("kt"));
    }

    @Test
    public void notificationLightRowsFollowTheirFeatureAndNothingElseIsBorrowed() {
        String json = "{\"sections\":[{\"id\":\"s\",\"title\":\"t\",\"order\":1}],\"features\":["
            + "{\"id\":\"system_notification_light\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"system_notification_light\"],"
            + "\"screen\":{\"xml\":\"x\"},\"status\":\"untested\"}]}";
        FeatureRegistry r = FeatureRegistry.parse(new StringReader(json));
        for (String row : new String[]{"open_default", "open_charging", "open_full", "open_low", "add_app", "test"}) {
            String key = "prefs_key_system_notification_light_" + row;
            assertEquals(row, HIDDEN, new FeatureVisibility(r, false, 3f, p -> true).stateOfKey(key));
            assertEquals(row, VISIBLE, new FeatureVisibility(r, true, 3f, p -> true).stateOfKey(key));
        }
        assertEquals(HIDDEN, new FeatureVisibility(r, true, 3f, p -> true).stateOfKey("prefs_key_system_notification_light_other"));
    }

    @Test
    public void prefixedKeysResolve() {
        assertEquals(VISIBLE, visibility(false, 3f).stateOfKey("prefs_key_kv"));
    }

    @Test
    public void osRangeDisablesInsteadOfHiding() {
        assertEquals(DISABLED_OS, visibility(false, 3f).stateOfKey("ko"));
        assertEquals(VISIBLE, visibility(false, 4f).stateOfKey("ko"));
    }

    @Test
    public void osRangeNeverRevealsAHiddenFeature() {
        assertEquals(HIDDEN, visibility(false, 4f).stateOfKey("ku"));
        assertEquals(HIDDEN, visibility(true, 4f).stateOfKey("kd"));
    }

    @Test
    public void appSurfaceIsAlwaysVisible() {
        assertEquals(VISIBLE, visibility(false, 3f).stateOfKey("ka"));
    }
}
