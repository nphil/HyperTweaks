package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LightPlannerTest {
    private static LightSettings settings(boolean master, boolean whileOn, boolean ignoreDnd,
                                          boolean charging, boolean full, boolean low, LightRules rules) {
        return new LightSettings(master, whileOn, ignoreDnd, charging, full, low,
            LightSettings.defaultCharging(), LightSettings.defaultFull(), LightSettings.defaultLow(),
            LightSettings.DEFAULT_LOW_LEVEL, rules, 100, false, 22, 7, 30, false);
    }

    private static LightSettings settings(boolean whileOn, boolean ignoreDnd, boolean charging, boolean full, boolean low) {
        return settings(true, whileOn, ignoreDnd, charging, full, low, LightRules.empty());
    }

    private static final LightSettings DEFAULT = settings(false, false, false, false, false);
    private static final LightRequest STEADY = new LightRequest(0xFF00FF00, false, 0, 0, null);
    private static final LightRequest BLINKING = new LightRequest(0xFF0000FF, true, 300, 700, null);
    private static final BatteryState UNPLUGGED_HIGH = new BatteryState(80, false, false);

    private static Plan plan(LightSettings s, LightRequest n, BatteryState b, boolean screenOn, boolean dnd) {
        return LightPlanner.plan(s, n, b, screenOn, dnd, null);
    }

    @Test
    public void steadyRequestStaysSteadyAndBlinkingRequestKeepsItsTiming() {
        assertEquals(Plan.solid(0x00FF00), plan(DEFAULT, STEADY, UNPLUGGED_HIGH, false, false));
        assertEquals(Plan.blink(0x0000FF, 300, 700), plan(DEFAULT, BLINKING, UNPLUGGED_HIGH, false, false));
    }

    @Test
    public void masterOffMeansDarkWhateverElseIsOn() {
        LightSettings off = settings(false, true, true, true, true, true, LightRules.empty());
        assertEquals(Plan.OFF, plan(off, STEADY, new BatteryState(5, false, false), false, false));
        assertEquals(Plan.OFF, plan(off, null, new BatteryState(100, true, true), false, false));
    }

    @Test
    public void screenOnKeepsItDarkUnlessAlwaysIsChosen() {
        assertEquals(Plan.OFF, plan(DEFAULT, STEADY, UNPLUGGED_HIGH, true, false));
        assertEquals(Plan.solid(0x00FF00), plan(settings(true, false, false, false, false), STEADY, UNPLUGGED_HIGH, true, false));
    }

    @Test
    public void doNotDisturbSilencesNotificationsButNotTheBattery() {
        BatteryState low = new BatteryState(10, false, false);
        assertEquals(Plan.blink(0xFF0000, 500, 2500), plan(settings(false, false, false, false, true), STEADY, low, false, true));
        assertEquals(Plan.OFF, plan(DEFAULT, STEADY, UNPLUGGED_HIGH, false, true));
        assertEquals(Plan.solid(0x00FF00), plan(settings(false, true, false, false, false), STEADY, UNPLUGGED_HIGH, false, true));
    }

    @Test
    public void lowBatteryBlinksRedAndIsNotShadowedByAnythingBeforeItReachesThePlanner() {
        // with the battery notices dropped upstream there is no request, so the red blink shows
        assertEquals(Plan.blink(0xFF0000, 500, 2500),
            plan(settings(false, false, false, false, true), null, new BatteryState(14, false, false), false, false));
        assertEquals(Plan.OFF,
            plan(settings(false, false, false, false, true), null, new BatteryState(16, false, false), false, false));
    }

    @Test
    public void theLowLevelIsAdjustable() {
        LightSettings s = new LightSettings(true, false, false, false, false, true,
            LightSettings.defaultCharging(), LightSettings.defaultFull(), LightSettings.defaultLow(),
            30, LightRules.empty(), 100, false, 22, 7, 30, false);
        assertEquals(Plan.blink(0xFF0000, 500, 2500), plan(s, null, new BatteryState(30, false, false), false, false));
    }

    @Test
    public void aRuleEffectOverridesTheAppsOwnAndKeepsTheNotificationColourWhenOwn() {
        LedEffect breathe = new LedEffect.Builder().type(LedEffect.Type.BREATHE).period(3000).build();
        LightRequest withRule = new LightRequest(0xFF00FF00, false, 0, 0, breathe);
        assertEquals(Plan.breathe(0x00FF00, 3000), plan(DEFAULT, withRule, null, false, false));
        LedEffect fixed = LedEffect.solid(0xFF00FF);
        assertEquals(Plan.solid(0xFF00FF), plan(DEFAULT, new LightRequest(0xFF00FF00, false, 0, 0, fixed), null, false, false));
    }

    @Test
    public void theDefaultRuleAppliesWhenNoSpecificRuleDoes() {
        LightRules rules = LightRules.empty().with(LightRules.DEFAULT, LedEffect.breathe(0x00FFFF, 2000));
        LightSettings s = settings(true, false, false, false, false, false, rules);
        s = settings(true, false, false, false, false, false, rules);
        assertEquals(Plan.breathe(0x00FFFF, 2000), plan(s, STEADY, null, false, false));
    }

    @Test
    public void aNoLightRuleLeavesTheBatteryToShow() {
        LightRequest none = new LightRequest(0xFF00FF00, false, 0, 0, LedEffect.NONE);
        assertEquals(Plan.OFF, plan(DEFAULT, none, null, false, false));
        assertEquals(Plan.blink(0xFF0000, 500, 2500),
            plan(settings(false, false, false, false, true), none, new BatteryState(5, false, false), false, false));
    }

    @Test
    public void paletteEffectsFollowTheLivePalette() {
        LedEffect pal = new LedEffect.Builder().type(LedEffect.Type.CROSSFADE).source(LedEffect.Source.PALETTE).build();
        Plan p = LightPlanner.plan(DEFAULT, new LightRequest(0xFF00FF00, false, 0, 0, pal), null, false, false,
            new int[]{0xAA0000, 0x00BB00});
        assertEquals(2, p.effect.colorCount());
        assertEquals(0xAA0000, p.effect.color(0));
    }

    @Test
    public void absurdBlinkTimesAreClamped() {
        LightRequest fast = new LightRequest(0xFFFF0000, true, 1, 999999, null);
        assertEquals(Plan.blink(0xFF0000, 50, 10000), plan(DEFAULT, fast, null, false, false));
    }

    @Test
    public void batteryStatesFollowTheirOwnSwitchesAndEffects() {
        LightSettings all = settings(false, false, true, true, true);
        assertEquals(Plan.breathe(0xFFA000, 4000), plan(all, null, new BatteryState(50, true, false), false, false));
        assertEquals(Plan.solid(0x00FF00), plan(all, null, new BatteryState(100, true, true), false, false));
        assertEquals(Plan.OFF, plan(all, null, new BatteryState(50, false, false), false, false));
        assertEquals(Plan.OFF, plan(DEFAULT, null, new BatteryState(5, false, false), false, false));
        assertEquals(Plan.OFF, plan(DEFAULT, null, new BatteryState(50, true, false), false, false));
    }

    @Test
    public void lowBatteryDoesNotBlinkWhileCharging() {
        assertEquals(Plan.OFF, plan(settings(false, false, false, false, true), null, new BatteryState(5, true, false), false, false));
    }

    @Test
    public void aNotificationBeatsTheBattery() {
        assertEquals(Plan.solid(0x00FF00), plan(settings(false, false, true, true, true), STEADY, new BatteryState(100, true, true), false, false));
    }

    @Test
    public void aRequestWithNoColourIsNoRequest() {
        assertEquals(Plan.OFF, plan(DEFAULT, new LightRequest(0, false, 0, 0, null), null, false, false));
    }

    @Test
    public void settledPlansKeepTheirColourButStopMoving() {
        Plan breathing = Plan.breathe(0xFFA000, 4000).settled();
        assertEquals(LedEffect.Type.SOLID, breathing.effect.type);
        assertEquals(0xFFA000, breathing.effect.color(0));
        assertEquals(false, breathing.animated());
        assertEquals(LedEffect.Type.SOLID, Plan.blink(0xFF0000, 500, 2500).settled().effect.type);
        assertEquals(Plan.OFF, Plan.OFF.settled());
    }

    @Test
    public void aPreviewShowsTheEffectInTheGivenColour() {
        LedEffect own = new LedEffect.Builder().type(LedEffect.Type.BREATHE).period(2000).build();
        assertEquals(Plan.breathe(0x336699, 2000), LightPlanner.preview(own, 0x336699, null));
        assertEquals(Plan.solid(0x336699), LightPlanner.preview(LedEffect.APP, 0x336699, null));
        assertEquals(Plan.OFF, LightPlanner.preview(LedEffect.NONE, 0x336699, null));
    }
}
