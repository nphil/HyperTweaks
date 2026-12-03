package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class LookSwitchesTest {
    private static final String SETTINGS = "com.android.settings";

    private static Set<String> on(String... keys) {
        return new HashSet<>(Set.of(keys));
    }

    @Test
    public void everythingOffMeansNothing() {
        assertTrue(LookSwitches.activeLayers(SETTINGS, k -> false).isEmpty());
    }

    @Test
    public void masterSurfaceAndLayerAreAllNeeded() {
        Set<String> all = on(LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS);
        assertEquals(Set.of("colors"), LookSwitches.activeLayers(SETTINGS, all::contains));
        for (String missing : new String[]{LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS}) {
            Set<String> s = new HashSet<>(all);
            s.remove(missing);
            assertTrue(missing, LookSwitches.activeLayers(SETTINGS, s::contains).isEmpty());
        }
    }

    @Test
    public void otherPackagesHaveNoSurfaceYet() {
        Set<String> all = on(LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS);
        assertTrue(LookSwitches.activeLayers("com.android.systemui", all::contains).isEmpty());
    }
}
