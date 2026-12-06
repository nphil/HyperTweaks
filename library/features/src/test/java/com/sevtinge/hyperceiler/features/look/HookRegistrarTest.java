package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.util.Set;
import org.junit.Test;

public class HookRegistrarTest {
    @Test
    public void theAllowedListIsExactlySectionFour() {
        assertEquals(Set.of(HookRegistrar.Point.PROCESS_START, HookRegistrar.Point.RESOURCES_CREATED,
            HookRegistrar.Point.LAYOUT_INFLATED, HookRegistrar.Point.TYPEFACE_LOOKUP, HookRegistrar.Point.HEADER_BIND, HookRegistrar.Point.DIALOG_BUTTONS,
            HookRegistrar.Point.PLUGIN_LOADED, HookRegistrar.Point.CC_BLUR_STATE,
            HookRegistrar.Point.CC_TILE_BG, HookRegistrar.Point.CC_BACKDROP, HookRegistrar.Point.PAGE_INFLATED, HookRegistrar.Point.CARD_ROWS,
            HookRegistrar.Point.ROW_OUTLINE, HookRegistrar.Point.LIST_CARD_FILL, HookRegistrar.Point.ROW_BOUND, HookRegistrar.Point.SWITCH_CREATED, HookRegistrar.Point.TITLE_CREATED,
            HookRegistrar.Point.TITLE_ALIGN, HookRegistrar.Point.CC_TILE_SIZE, HookRegistrar.Point.CC_TILE_ICON, HookRegistrar.Point.CC_TILE_LABEL, HookRegistrar.Point.CC_MEDIA_SIZE, HookRegistrar.Point.CC_SLIDER_SIZE, HookRegistrar.Point.POWER_ROUTE, HookRegistrar.Point.VOLUME_COLUMN, HookRegistrar.Point.LOCK_CLOCK, HookRegistrar.Point.MOTION_SPRING, HookRegistrar.Point.WIFI_CARD, HookRegistrar.Point.SPLIT_PANE, HookRegistrar.Point.LOCK_CLOCK_OWN, HookRegistrar.Point.LOCK_SIGNATURE, HookRegistrar.Point.LOCK_INDICATION, HookRegistrar.Point.UNLOCK_PIN_KEY, HookRegistrar.Point.RECENTS_HEADER, HookRegistrar.Point.RECENTS_CLEAR, HookRegistrar.Point.BATTERY_ICON, HookRegistrar.Point.SHARE_SHEET), HookRegistrar.allowed());
    }

    @Test
    public void aHookPointNotOnTheListIsRefused() {
        assertEquals(HookRegistrar.Point.RESOURCES_CREATED, HookRegistrar.require("RESOURCES_CREATED"));
        assertThrows(IllegalArgumentException.class, () -> HookRegistrar.require("RESOURCES_GET_VALUE"));
        assertThrows(IllegalArgumentException.class, () -> HookRegistrar.require("View.onDraw"));
        assertThrows(IllegalArgumentException.class, () -> HookRegistrar.require(""));
    }
}
