package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class LookSwitchesTest {
    private static final String SETTINGS = "com.android.settings";
    private static final String SYSTEMUI = "com.android.systemui";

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
    public void systemUiSurfacesAreSeparateSwitches() {
        Set<String> all = on(LookSwitches.MASTER, LookSwitches.SURFACE_SHADE, LookSwitches.SURFACE_VOLUME, LookSwitches.LAYER_COLORS);
        assertEquals(Set.of("shade", "volume"), LookSwitches.activeSurfaces(SYSTEMUI, all::contains));
        assertEquals(Set.of("colors"), LookSwitches.activeLayers(SYSTEMUI, all::contains));
        // A Settings switch does not turn anything on in SystemUI, and the other way round.
        Set<String> settingsOnly = on(LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS);
        assertTrue(LookSwitches.activeLayers(SYSTEMUI, settingsOnly::contains).isEmpty());
        assertTrue(LookSwitches.activeLayers(SETTINGS, all::contains).isEmpty());
    }

    @Test
    public void systemUiNeedsItsOwnAndThePluginTable() {
        assertEquals(java.util.List.of("systemui", "plugin"),
            LookSwitches.targets(SYSTEMUI).stream().map(LookSwitches.Target::table).toList());
        // The plugin's table is only in play while the Control Center or the volume surface is on.
        assertEquals(java.util.List.of("systemui"),
            LookSwitches.targets(SYSTEMUI, Set.of("shade", "dialogs")).stream().map(LookSwitches.Target::table).toList());
        assertEquals(java.util.List.of("systemui", "plugin"),
            LookSwitches.targets(SYSTEMUI, Set.of("cc")).stream().map(LookSwitches.Target::table).toList());
        assertEquals(java.util.List.of("settings"),
            LookSwitches.targets(SETTINGS, Set.of("settings")).stream().map(LookSwitches.Target::table).toList());
        assertEquals(java.util.List.of("settings"), LookSwitches.targets(SETTINGS).stream().map(LookSwitches.Target::table).toList());
        assertTrue(LookSwitches.targets("com.android.phone").isEmpty());
        assertTrue(!LookSwitches.hasSurface("com.android.phone"));
    }

    @Test
    public void anItemRunsOnlyWhereTheLookIsOnAndItsOwnSwitchIsOn() {
        Set<String> all = on(LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_ICONS);
        assertEquals(Set.of("icons"), LookSwitches.activeItems(SETTINGS, all::contains));
        for (String missing : new String[]{LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_ICONS}) {
            Set<String> s = new HashSet<>(all);
            s.remove(missing);
            assertTrue(missing, LookSwitches.activeItems(SETTINGS, s::contains).isEmpty());
        }
        assertTrue(LookSwitches.activeItems(SYSTEMUI, all::contains).isEmpty());
        Set<String> both = new HashSet<>(all);
        both.add(LookSwitches.ITEM_DIALOG_BUTTONS);
        assertEquals(Set.of("icons", "dialogbuttons"), LookSwitches.activeItems(SETTINGS, both::contains));
    }

    @Test
    public void everySettingsItemHasItsOwnSwitchAndOnlyRunsWithIt() {
        String[][] items = {{LookSwitches.ITEM_ROWS, "rows"}, {LookSwitches.ITEM_CONTROLS, "controls"}, {LookSwitches.ITEM_TITLE, "title"},
            {LookSwitches.ITEM_CHEVRONS, "chevrons"}, {LookSwitches.ITEM_HEADERS, "headers"}};
        for (String[] item : items) {
            Set<String> s = on(LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS, item[0]);
            assertEquals(item[0], Set.of(item[1]), LookSwitches.activeItems(SETTINGS, s::contains));
            assertTrue(item[0], LookSwitches.activeItems(SYSTEMUI, s::contains).isEmpty());
            assertTrue(item[0], LookSwitches.ALL_KEYS.contains(item[0]));
        }
    }

    @Test
    public void thePowerMenuIsASurfaceOfItsOwn() {
        Set<String> power = on(LookSwitches.MASTER, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_POWER);
        assertEquals(Set.of("power"), LookSwitches.activeSurfaces(SYSTEMUI, power::contains));
        assertEquals(Set.of("power"), LookSwitches.activeItems(SYSTEMUI, power::contains));
        // It needs no plugin table and no volume panel.
        assertEquals(java.util.List.of("systemui"),
            LookSwitches.targets(SYSTEMUI, Set.of("power")).stream().map(LookSwitches.Target::table).toList());
        for (String missing : new String[]{LookSwitches.MASTER, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_POWER}) {
            Set<String> s = new HashSet<>(power);
            s.remove(missing);
            assertTrue(missing, LookSwitches.activeItems(SYSTEMUI, s::contains).isEmpty());
        }
        assertTrue(LookSwitches.activeItems(SETTINGS, power::contains).isEmpty());
        // The volume panel on its own does not bring the power menu in, and the power menu does not bring the volume panel in.
        Set<String> volume = on(LookSwitches.MASTER, LookSwitches.SURFACE_VOLUME, LookSwitches.LAYER_COLORS);
        assertEquals(Set.of("volume"), LookSwitches.activeItems(SYSTEMUI, volume::contains));
        assertEquals(Set.of("volume"), LookSwitches.activeSurfaces(SYSTEMUI, volume::contains));
    }

    @Test
    public void thePinPadKeysNeedTheirOwnSwitchAndTheLockSurface() {
        Set<String> lock = on(LookSwitches.MASTER, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_LOCK);
        assertEquals(Set.of("lock"), LookSwitches.activeItems(SYSTEMUI, lock::contains));
        Set<String> pad = on(LookSwitches.MASTER, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_LOCK, LookSwitches.ITEM_UNLOCK_PAD);
        assertEquals(Set.of("lock", "unlockpad"), LookSwitches.activeItems(SYSTEMUI, pad::contains));
        Set<String> padOnly = on(LookSwitches.MASTER, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_UNLOCK_PAD);
        assertTrue(LookSwitches.activeItems(SYSTEMUI, padOnly::contains).isEmpty());
        assertTrue(LookSwitches.activeSurfaces(SYSTEMUI, padOnly::contains).isEmpty());
        assertTrue(LookSwitches.ALL_KEYS.contains(LookSwitches.ITEM_UNLOCK_PAD));
        assertTrue(LookSwitches.activeItems(SETTINGS, pad::contains).isEmpty());
    }

    @Test
    public void theLockScreenIsASurfaceOfItsOwn() {
        Set<String> lock = on(LookSwitches.MASTER, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_LOCK);
        assertEquals(Set.of("lock"), LookSwitches.activeSurfaces(SYSTEMUI, lock::contains));
        assertEquals(Set.of("lock"), LookSwitches.activeItems(SYSTEMUI, lock::contains));
        assertEquals(java.util.List.of("systemui"),
            LookSwitches.targets(SYSTEMUI, Set.of("lock")).stream().map(LookSwitches.Target::table).toList());
        for (String missing : new String[]{LookSwitches.MASTER, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_LOCK}) {
            Set<String> s = new HashSet<>(lock);
            s.remove(missing);
            assertTrue(missing, LookSwitches.activeItems(SYSTEMUI, s::contains).isEmpty());
        }
        assertTrue(LookSwitches.activeItems(SETTINGS, lock::contains).isEmpty());
        assertTrue(LookSwitches.ALL_KEYS.contains(LookSwitches.ITEM_LOCK));
    }

    @Test
    public void theTwoPaneLayoutIsASurfaceOfItsOwnInSettings() {
        Set<String> panes = on(LookSwitches.MASTER, LookSwitches.LAYER_SHAPES, LookSwitches.ITEM_PANES);
        assertEquals(Set.of("panes"), LookSwitches.activeSurfaces(SETTINGS, panes::contains));
        assertEquals(Set.of("panes"), LookSwitches.activeItems(SETTINGS, panes::contains));
        for (String missing : new String[]{LookSwitches.MASTER, LookSwitches.LAYER_SHAPES, LookSwitches.ITEM_PANES}) {
            Set<String> s = new HashSet<>(panes);
            s.remove(missing);
            assertTrue(missing, LookSwitches.activeItems(SETTINGS, s::contains).isEmpty());
        }
        assertTrue(LookSwitches.activeItems(SYSTEMUI, panes::contains).isEmpty());
        // The Settings page colours (surface settings) stay off when only the layout is on.
        Set<String> rows = on(LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_ROWS);
        assertEquals(Set.of("settings"), LookSwitches.activeSurfaces(SETTINGS, rows::contains));
        assertTrue(LookSwitches.ALL_KEYS.contains(LookSwitches.ITEM_PANES));
    }

    @Test
    public void motionRunsInEveryHostThatHasASurfaceAndNeverWithoutOne() {
        Set<String> settings = on(LookSwitches.MASTER, LookSwitches.SURFACE_SETTINGS, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_MOTION);
        assertEquals(Set.of("motion"), LookSwitches.activeItems(SETTINGS, settings::contains));
        Set<String> shade = on(LookSwitches.MASTER, LookSwitches.SURFACE_SHADE, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_MOTION);
        assertEquals(Set.of("motion"), LookSwitches.activeItems(SYSTEMUI, shade::contains));
        for (String missing : new String[]{LookSwitches.MASTER, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_MOTION}) {
            Set<String> s = new HashSet<>(shade);
            s.remove(missing);
            assertTrue(missing, LookSwitches.activeItems(SYSTEMUI, s::contains).isEmpty());
        }
        assertTrue(LookSwitches.ALL_KEYS.contains(LookSwitches.ITEM_MOTION));
    }

    @Test
    public void theControlCenterItemNeedsTheControlCenterSurface() {
        Set<String> all = on(LookSwitches.MASTER, LookSwitches.SURFACE_CC, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_CC);
        assertEquals(Set.of("cc"), LookSwitches.activeItems(SYSTEMUI, all::contains));
        for (String missing : new String[]{LookSwitches.MASTER, LookSwitches.SURFACE_CC, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_CC}) {
            Set<String> s = new HashSet<>(all);
            s.remove(missing);
            assertTrue(missing, LookSwitches.activeItems(SYSTEMUI, s::contains).isEmpty());
        }
        // Another SystemUI surface being on does not run it.
        Set<String> shade = on(LookSwitches.MASTER, LookSwitches.SURFACE_SHADE, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_CC);
        assertTrue(LookSwitches.activeItems(SYSTEMUI, shade::contains).isEmpty());
        assertTrue(LookSwitches.activeItems(SETTINGS, all::contains).isEmpty());
    }

    @Test
    public void theLauncherSecurityCenterShareSheetAndStatusBarItemsHaveSwitchesOfTheirOwn() {
        Set<String> recents = on(LookSwitches.MASTER, LookSwitches.LAYER_SHAPES, LookSwitches.ITEM_RECENTS);
        assertEquals(Set.of("recents"), LookSwitches.activeSurfaces("com.miui.home", recents::contains));
        assertEquals(Set.of("recents"), LookSwitches.activeItems("com.miui.home", recents::contains));
        Set<String> share = on(LookSwitches.MASTER, LookSwitches.LAYER_SHAPES, LookSwitches.ITEM_SHARE);
        assertEquals(Set.of("share"), LookSwitches.activeSurfaces("com.android.intentresolver", share::contains));
        assertEquals(Set.of("share"), LookSwitches.activeItems("com.android.intentresolver", share::contains));
        Set<String> security = on(LookSwitches.MASTER, LookSwitches.LAYER_SHAPES, LookSwitches.LAYER_COLORS, LookSwitches.ITEM_SECURITY,
            LookSwitches.ITEM_ROWS, LookSwitches.ITEM_CONTROLS);
        assertEquals(Set.of("security"), LookSwitches.activeSurfaces("com.miui.securitycenter", security::contains));
        assertTrue(LookSwitches.activeItems("com.miui.securitycenter", security::contains).contains("rows"));
        Set<String> bar = on(LookSwitches.MASTER, LookSwitches.LAYER_SHAPES, LookSwitches.ITEM_BATTERY, LookSwitches.ITEM_STATUSICONS);
        assertEquals(Set.of("battery", "statusicons"), LookSwitches.activeItems(SYSTEMUI, bar::contains));
        assertTrue(LookSwitches.activeSurfaces(SYSTEMUI, bar::contains).contains("statusicons"));
        // One host's switch turns nothing on in another host, and no host runs an item whose own switch is off.
        for (String host : new String[]{SETTINGS, "com.miui.securitycenter"}) {
            assertTrue(host, LookSwitches.activeItems(host, recents::contains).isEmpty());
            assertTrue(host, LookSwitches.activeItems(host, share::contains).isEmpty());
        }
        assertTrue(LookSwitches.activeItems("com.miui.home", share::contains).isEmpty());
        assertTrue(LookSwitches.activeItems("com.miui.home", k -> false).isEmpty());
    }

    @Test
    public void theShareSheetLooksOnlyInItsChooserProcess() {
        assertTrue(LookSwitches.isSurfaceProcess("com.android.intentresolver", "com.android.intentresolver:chooser"));
        assertFalse(LookSwitches.isSurfaceProcess("com.android.intentresolver", "com.android.intentresolver:resolver"));
        assertTrue(LookSwitches.isSurfaceProcess(SYSTEMUI, SYSTEMUI));
        assertFalse(LookSwitches.isSurfaceProcess(SYSTEMUI, SYSTEMUI + ":chooser"));
        assertFalse(LookSwitches.isSurfaceProcess(SETTINGS, null));
    }
}
