package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LightPlannerTest {
    private static LightSettings settings(boolean whileOn, boolean ignoreDnd, LightSettings.Effect effect,
                                          boolean charging, boolean full, boolean low) {
        return new LightSettings(true, whileOn, ignoreDnd, effect, charging, full, low, AppColors.empty());
    }

    private static final LightSettings DEFAULT =
        settings(false, false, LightSettings.Effect.APP, false, false, false);
    private static final LightRequest STEADY = new LightRequest(0xFF00FF00, false, 0, 0);
    private static final LightRequest BLINKING = new LightRequest(0xFF0000FF, true, 300, 700);
    private static final BatteryState UNPLUGGED_HIGH = new BatteryState(80, false, false);

    @Test
    public void steadyRequestStaysSteadyAndBlinkingRequestKeepsItsTiming() {
        assertEquals(Plan.solid(0x00FF00), LightPlanner.plan(DEFAULT, STEADY, UNPLUGGED_HIGH, false, false));
        assertEquals(Plan.blink(0x0000FF, 300, 700), LightPlanner.plan(DEFAULT, BLINKING, UNPLUGGED_HIGH, false, false));
    }

    @Test
    public void masterOffMeansDark() {
        LightSettings off = new LightSettings(false, true, true, LightSettings.Effect.APP, true, true, true, AppColors.empty());
        assertEquals(Plan.OFF, LightPlanner.plan(off, STEADY, new BatteryState(5, false, false), false, false));
    }

    @Test
    public void screenOnKeepsItDarkUnlessAlwaysIsChosen() {
        assertEquals(Plan.OFF, LightPlanner.plan(DEFAULT, STEADY, UNPLUGGED_HIGH, true, false));
        LightSettings always = settings(true, false, LightSettings.Effect.APP, false, false, false);
        assertEquals(Plan.solid(0x00FF00), LightPlanner.plan(always, STEADY, UNPLUGGED_HIGH, true, false));
    }

    @Test
    public void doNotDisturbSilencesNotificationsButNotTheBattery() {
        LightSettings lowOn = settings(false, false, LightSettings.Effect.APP, false, false, true);
        BatteryState low = new BatteryState(10, false, false);
        assertEquals(Plan.blink(0xFF0000, 500, 2500), LightPlanner.plan(lowOn, STEADY, low, false, true));
        assertEquals(Plan.OFF, LightPlanner.plan(DEFAULT, STEADY, UNPLUGGED_HIGH, false, true));
    }

    @Test
    public void ignoreDndKeepsNotificationsLit() {
        LightSettings s = settings(false, true, LightSettings.Effect.APP, false, false, false);
        assertEquals(Plan.solid(0x00FF00), LightPlanner.plan(s, STEADY, UNPLUGGED_HIGH, false, true));
    }

    @Test
    public void chosenEffectOverridesTheAppsOwn() {
        LightSettings breathe = settings(false, false, LightSettings.Effect.BREATHE, false, false, false);
        assertEquals(Plan.breathe(0x00FF00, Breath.DEFAULT_PERIOD_MS), LightPlanner.plan(breathe, STEADY, null, false, false));
        assertEquals(Plan.breathe(0x0000FF, 1500), LightPlanner.plan(breathe, BLINKING, null, false, false));
        LightSettings blink = settings(false, false, LightSettings.Effect.BLINK, false, false, false);
        assertEquals(Plan.blink(0x00FF00, 500, 2000), LightPlanner.plan(blink, STEADY, null, false, false));
        LightSettings solid = settings(false, false, LightSettings.Effect.SOLID, false, false, false);
        assertEquals(Plan.solid(0x0000FF), LightPlanner.plan(solid, BLINKING, null, false, false));
    }

    @Test
    public void absurdBlinkTimesAreClamped() {
        LightRequest fast = new LightRequest(0xFFFF0000, true, 1, 999999);
        assertEquals(Plan.blink(0xFF0000, 50, 10000), LightPlanner.plan(DEFAULT, fast, null, false, false));
    }

    @Test
    public void batteryStatesFollowTheirOwnSwitches() {
        LightSettings all = settings(false, false, LightSettings.Effect.APP, true, true, true);
        assertEquals(Plan.breathe(0xFFA000, 4000), LightPlanner.plan(all, null, new BatteryState(50, true, false), false, false));
        assertEquals(Plan.solid(0x00FF00), LightPlanner.plan(all, null, new BatteryState(100, true, true), false, false));
        assertEquals(Plan.OFF, LightPlanner.plan(all, null, new BatteryState(50, false, false), false, false));
        assertEquals(Plan.blink(0xFF0000, 500, 2500), LightPlanner.plan(all, null, new BatteryState(15, false, false), false, false));
        assertEquals(Plan.OFF, LightPlanner.plan(DEFAULT, null, new BatteryState(5, false, false), false, false));
        assertEquals(Plan.OFF, LightPlanner.plan(DEFAULT, null, new BatteryState(50, true, false), false, false));
    }

    @Test
    public void lowBatteryDoesNotBlinkWhileCharging() {
        LightSettings lowOnly = settings(false, false, LightSettings.Effect.APP, false, false, true);
        assertEquals(Plan.OFF, LightPlanner.plan(lowOnly, null, new BatteryState(5, true, false), false, false));
    }

    @Test
    public void aNotificationBeatsTheBattery() {
        LightSettings all = settings(false, false, LightSettings.Effect.APP, true, true, true);
        assertEquals(Plan.solid(0x00FF00), LightPlanner.plan(all, STEADY, new BatteryState(100, true, true), false, false));
    }

    @Test
    public void aRequestWithNoColourIsNoRequest() {
        assertEquals(Plan.OFF, LightPlanner.plan(DEFAULT, new LightRequest(0, false, 0, 0), null, false, false));
    }

    @Test
    public void settledPlansKeepTheirColourButStopMoving() {
        assertEquals(Plan.solid(0xFFA000), Plan.breathe(0xFFA000, 4000).settled());
        assertEquals(Plan.solid(0xFF0000), Plan.blink(0xFF0000, 500, 2500).settled());
        assertEquals(Plan.OFF, Plan.OFF.settled());
    }
}
