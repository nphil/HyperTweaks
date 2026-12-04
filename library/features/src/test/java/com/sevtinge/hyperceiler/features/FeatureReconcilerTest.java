package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.util.Map;
import java.util.TreeMap;
import org.junit.Test;

public class FeatureReconcilerTest {
    private static final String JSON = "{\"sections\":[{\"id\":\"s\",\"title\":\"t\",\"order\":1}],\"features\":["
        + "{\"id\":\"ver\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"kv\"],\"screen\":{\"xml\":\"x\"},\"status\":\"verified\"},"
        + "{\"id\":\"unt\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"ku\",\"ku_value\"],\"screen\":{\"xml\":\"x\"},\"status\":\"untested\"},"
        + "{\"id\":\"drp\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"kd\"],\"screen\":{\"xml\":\"x\"},\"status\":\"dropped\"},"
        + "{\"id\":\"os4\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"ko\"],\"screen\":{\"xml\":\"x\"},\"status\":\"verified\",\"os\":{\"min\":4}},"
        + "{\"id\":\"app\",\"section\":\"s\",\"target\":\"p\",\"keys\":[\"settings_icon\"],\"status\":\"untested\",\"surface\":\"app\"}]}";

    private static final String HOOKS = "{\"booleans\":[\"kv\",\"ku\",\"kd\",\"ko\",\"free\",\"on_by_default\",\"core_on\",\"allow_hook\",\"framework_api_allow_hook\"],"
        + "\"other\":[\"ku_value\",\"settings_icon\",\"unlisted_value\"],"
        + "\"defaultOn\":[\"on_by_default\",\"core_on\",\"framework_api_allow_hook\",\"kd\"]}";

    private final FakeStore store = new FakeStore();
    private final FakeStore stash = new FakeStore();

    private FeatureReconciler.Result run(boolean showUntested, float os) {
        FeatureVisibility v = new FeatureVisibility(FeatureRegistry.parse(new StringReader(JSON)), showUntested, os, p -> true);
        return FeatureReconciler.reconcile(v, HookKeyIndex.parse(new StringReader(HOOKS)), store, stash);
    }

    @Test
    public void hiddenBooleanThatIsOnIsSwitchedOffAndStashed() {
        store.put("ku", true);
        store.put("kd", true);
        run(false, 3f);
        assertEquals(false, store.get("ku"));
        assertEquals(false, store.get("kd"));
        assertEquals(true, stash.get("ku"));
    }

    @Test
    public void visibleKeysAreLeftAlone() {
        store.put("kv", true);
        store.put("ku", true);
        run(true, 3f);
        assertEquals(true, store.get("kv"));
        assertEquals(true, store.get("ku"));
        assertNull(stash.get("kv"));
    }

    @Test
    public void keyThatIsOnWhenAbsentGetsAnExplicitFalse() {
        FeatureReconciler.Result r = run(false, 3f);
        assertEquals(false, store.get("on_by_default"));
        assertEquals(false, store.get("core_on"));
        assertEquals(false, store.get("kd"));
        assertTrue(r.forcedOff().contains("on_by_default"));
        // keys that are off when absent stay absent
        assertNull(store.get("free"));
        assertNull(store.get("kv"));
    }

    @Test
    public void infrastructureKeysAreNeverTouched() {
        store.put("allow_hook", true);
        store.put("framework_api_allow_hook", true);
        run(false, 3f);
        assertEquals(true, store.get("allow_hook"));
        assertEquals(true, store.get("framework_api_allow_hook"));
        assertNull(stash.get("allow_hook"));
    }

    @Test
    public void hiddenValueKeysAreRemoved() {
        store.put("ku_value", "7");
        store.put("unlisted_value", 20);
        run(false, 3f);
        assertNull(store.get("ku_value"));
        assertNull(store.get("unlisted_value"));
        assertEquals("7", stash.get("ku_value"));
        assertEquals(20, stash.get("unlisted_value"));
    }

    @Test
    public void unlistedHookKeysAreSwitchedOff() {
        store.put("free", true);
        run(true, 3f);
        assertEquals(false, store.get("free"));
    }

    @Test
    public void appSurfaceKeysAreNeverReset() {
        store.put("settings_icon", "1");
        run(false, 3f);
        assertEquals("1", store.get("settings_icon"));
        assertNull(stash.get("settings_icon"));
    }

    @Test
    public void unlistedKeysThatHooksDoNotReadAreIgnored() {
        store.put("some_ui_pref", true);
        run(false, 3f);
        assertEquals(true, store.get("some_ui_pref"));
    }

    @Test
    public void showingAFeatureAgainBringsBackTheOldSettings() {
        store.put("ku", true);
        store.put("ku_value", "7");
        run(false, 3f);
        FeatureReconciler.Result r = run(true, 3f);
        assertEquals(true, store.get("ku"));
        assertEquals("7", store.get("ku_value"));
        assertTrue(r.restored().contains("ku"));
        assertNull(stash.get("ku"));
    }

    @Test
    public void restoreDoesNotOverwriteAValueChangedInTheMeantime() {
        store.put("ku_value", "7");
        run(false, 3f);
        store.put("ku_value", "9");
        run(true, 3f);
        assertEquals("9", store.get("ku_value"));
        assertNull(stash.get("ku_value"));
    }

    @Test
    public void featureThatWasOnByDefaultComesBackOn() {
        // "kd"-style: hidden while absent -> explicit false; visible later -> on again.
        String json = JSON.replace("\"keys\":[\"kv\"]", "\"keys\":[\"core_on\"]")
            .replace("\"status\":\"verified\"},{\"id\":\"unt\"", "\"status\":\"untested\"},{\"id\":\"unt\"");
        FeatureVisibility hidden = new FeatureVisibility(FeatureRegistry.parse(new StringReader(json)), false, 3f, p -> true);
        HookKeyIndex hooks = HookKeyIndex.parse(new StringReader(HOOKS));
        FeatureReconciler.reconcile(hidden, hooks, store, stash);
        assertEquals(false, store.get("core_on"));
        FeatureVisibility shown = new FeatureVisibility(hidden.registry(), true, 3f, p -> true);
        FeatureReconciler.reconcile(shown, hooks, store, stash);
        assertEquals(true, store.get("core_on"));
    }

    @Test
    public void featureOutsideItsOsRangeIsOffAndComesBackInRange() {
        store.put("ko", true);
        run(false, 3f);
        assertEquals(false, store.get("ko"));
        run(false, 4f);
        assertEquals(true, store.get("ko"));
    }

    @Test
    public void droppedFeatureStaysOffForever() {
        store.put("kd", true);
        run(true, 4f);
        run(true, 4f);
        assertEquals(false, store.get("kd"));
    }

    @Test
    public void secondRunChangesNothing() {
        store.put("ku", true);
        store.put("ku_value", "7");
        store.put("free", true);
        run(false, 3f);
        Map<String, Object> storeBefore = new TreeMap<>(store.values);
        Map<String, Object> stashBefore = new TreeMap<>(stash.values);
        FeatureReconciler.Result again = run(false, 3f);
        assertTrue(again.forcedOff().isEmpty());
        assertTrue(again.restored().isEmpty());
        assertEquals(storeBefore, store.values);
        assertEquals(stashBefore, stash.values);
    }

    @Test
    public void nonBooleanValueOnADefaultOnKeyBecomesExplicitFalse() {
        store.put("core_on", "garbage");
        run(false, 3f);
        assertEquals(false, store.get("core_on"));
        assertEquals("garbage", stash.get("core_on"));
    }
}
