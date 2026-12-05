package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

import org.junit.Test;

public class HookStatusModelTest {
    private static final String RULE = "com.x.rules.Blur";

    private static void init(HookStatusModel m, String rule) {
        m.record(rule, "INITIALIZING", "INIT_BEGIN");
    }

    @Test
    public void initFinishedWithAnInstallIsAttached() {
        HookStatusModel m = new HookStatusModel();
        init(m, RULE);
        m.record(RULE + "/A#b()", "INSTALLED", "INSTALL_OK");
        m.record(RULE, "INITIALIZED", "INIT_COMPLETE");
        assertEquals("attached", m.ruleStates().get(RULE));
    }

    @Test
    public void initFinishedWithoutInstallIsNoOp() {
        HookStatusModel m = new HookStatusModel();
        init(m, RULE);
        m.record(RULE, "INITIALIZED", "INIT_COMPLETE");
        assertEquals("no-op", m.ruleStates().get(RULE));
    }

    @Test
    public void anyFailureWinsOverInstalls() {
        HookStatusModel m = new HookStatusModel();
        init(m, RULE);
        m.record(RULE + "/A#b()", "INSTALLED", "INSTALL_OK");
        m.record(RULE + "/c.D", "FAILED", "CLASS_NOT_FOUND");
        m.record(RULE, "INITIALIZED", "INIT_COMPLETE");
        assertEquals("failed", m.ruleStates().get(RULE));
    }

    @Test
    public void callbackExceptionsCountAsFailed() {
        HookStatusModel m = new HookStatusModel();
        m.record(RULE + "/A#b()", "DEGRADED", "CALLBACK_EXCEPTION_OBSERVED");
        assertEquals("failed", m.ruleStates().get(RULE));
    }

    @Test
    public void aRuleLeftOutOnPurposeSaysWhy() {
        HookStatusModel m = new HookStatusModel();
        m.record(RULE, "SKIPPED", "needs-gestures_x");
        assertEquals("skipped:needs-gestures_x", m.ruleStates().get(RULE));
        assertEquals("skipped:needs-gestures_x",
            HookStatusModel.featureState(List.of(RULE), m.ruleStates(), null));
    }

    @Test
    public void aSkippedRuleLosesToAnAttachedOneInTheSameFeature() {
        HookStatusModel m = new HookStatusModel();
        m.record(RULE, "SKIPPED", "needs-x");
        String other = "com.x.rules.Other";
        init(m, other);
        m.record(other + "/A#b()", "INSTALLED", "INSTALL_OK");
        m.record(other, "INITIALIZED", "INIT_COMPLETE");
        assertEquals("attached", HookStatusModel.featureState(List.of(RULE, other), m.ruleStates(), null));
    }

    @Test
    public void falseConditionIsOff() {
        HookStatusModel m = new HookStatusModel();
        m.record(RULE, "NOT_APPLICABLE", "CONDITION_NOT_MET");
        assertEquals("off", m.ruleStates().get(RULE));
    }

    @Test
    public void declinedDexKitIsWaitingAndHotReloadPendingIsNot() {
        HookStatusModel m = new HookStatusModel();
        m.record(RULE, "WAITING", "DEXKIT_DECLINED");
        m.record("com.x.Other/A#b()", "WAITING", "HOT_RELOAD_PENDING");
        assertEquals("waiting", m.ruleStates().get(RULE));
        assertEquals("pending", m.ruleStates().get("com.x.Other"));
    }

    @Test
    public void startedButUnfinishedIsPending() {
        HookStatusModel m = new HookStatusModel();
        init(m, RULE);
        assertEquals("pending", m.ruleStates().get(RULE));
    }

    @Test
    public void moduleLevelEventsAreNotRules() {
        HookStatusModel m = new HookStatusModel();
        m.record("module.target", "INITIALIZING", "TARGET_READY");
        m.record("module.preferences", "FAILED", "PREFERENCES");
        m.record("java.unattributed/A#b()", "INSTALLED", "INSTALL_OK");
        m.record(null, "FAILED", "X");
        assertTrue(m.ruleStates().isEmpty());
    }

    @Test
    public void featureStateCombinesItsRules() {
        List<String> hooks = List.of("a", "b", "c");
        assertEquals("failed", HookStatusModel.featureState(hooks, Map.of("a", "attached", "b", "failed"), null));
        assertEquals("attached", HookStatusModel.featureState(hooks, Map.of("a", "no-op", "b", "attached"), null));
        assertEquals("no-op", HookStatusModel.featureState(hooks, Map.of("a", "off", "b", "no-op"), null));
        assertEquals("off", HookStatusModel.featureState(hooks, Map.of("c", "off"), null));
        assertEquals("skipped:not-registered", HookStatusModel.featureState(hooks, Map.of("zzz", "attached"), null));
    }

    @Test
    public void skippedProcessOverridesEveryRule() {
        assertEquals("skipped:os",
            HookStatusModel.featureState(List.of("a"), Map.of("a", "attached"), "os"));
    }

    @Test
    public void jsonCarriesStateSkipReasonAndRules() {
        HookStatusModel m = new HookStatusModel();
        init(m, RULE);
        m.record(RULE + "/A#b()", "INSTALLED", "INSTALL_OK");
        m.record(RULE + "/A#b()", "EXECUTED", "EXECUTED");
        m.record(RULE, "INITIALIZED", "INIT_COMPLETE");
        JsonObject loaded = m.toJson();
        assertEquals("loaded", loaded.get("state").getAsString());
        assertFalse(loaded.has("skipReason"));
        JsonObject rule = loaded.getAsJsonObject("rules").getAsJsonObject(RULE);
        assertEquals("attached", rule.get("state").getAsString());
        assertEquals(1, rule.get("installs").getAsInt());
        assertTrue(rule.get("executed").getAsBoolean());

        m.skip("safe-mode");
        JsonObject skipped = m.toJson();
        assertEquals("skipped", skipped.get("state").getAsString());
        assertEquals("safe-mode", skipped.get("skipReason").getAsString());
    }

    @Test
    public void statusFileHeaderAndFileName() {
        HookStatusModel m = new HookStatusModel();
        JsonObject root = HookStatusFile.build(m, "com.miui.home:x", "com.miui.home", 42, 7L, "boot", "/a.apk", 9L, 11L);
        assertEquals(42, root.get("pid").getAsInt());
        assertEquals("boot", root.get("bootId").getAsString());
        assertEquals("loaded", root.get("state").getAsString());
        assertEquals("hypertweaks-status-com.miui.home_x.json", HookStatusFile.fileName("com.miui.home:x"));
        assertEquals("hypertweaks-status-system.json", HookStatusFile.fileName("system"));
    }
}
