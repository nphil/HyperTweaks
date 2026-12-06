package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import org.junit.Test;

public class HookKeyIndexTest {
    private final HookKeyIndex index = HookKeyIndex.parse(new StringReader(
        "{\"booleans\":[\"a\",\"b\"],\"other\":[\"c\"],\"defaultOn\":[\"b\"]}"));

    @Test
    public void classifiesKeys() {
        assertTrue(index.isHookKey("a"));
        assertTrue(index.isHookKey("c"));
        assertFalse(index.isHookKey("z"));
        assertTrue(index.isBoolean("b"));
        assertFalse(index.isBoolean("c"));
        assertTrue(index.isDefaultOn("b"));
        assertFalse(index.isDefaultOn("a"));
    }

    @Test
    public void infraKeysAreRecognisedWithAndWithoutPrefix() {
        assertTrue(InfraKeys.isInfra("allow_hook"));
        assertTrue(InfraKeys.isInfra("prefs_key_framework_api_allow_hook"));
        assertTrue(InfraKeys.isInfra("home_safe_mode_enable"));
        assertTrue(InfraKeys.isInfra("debug_mode_com.x"));
        assertFalse(InfraKeys.isInfra("system_framework_core_patch_downgr"));
        assertFalse(InfraKeys.isInfra("home_drawer_blur"));
        assertTrue(InfraKeys.isInfra("system_notification_light_rules"));
        assertTrue(InfraKeys.isInfra("prefs_key_system_notification_light_fx_low"));
        assertFalse(InfraKeys.isInfra("system_notification_light_night"));
        assertEquals("a", FeatureRegistry.stripPrefix("prefs_key_a"));
    }
}
