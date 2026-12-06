package com.sevtinge.hyperceiler.features.notiflight;

/** What the user chose on the Notification light page. */
public final class LightSettings {
    public static final int DEFAULT_LOW_LEVEL = BatteryState.LOW_LEVEL;
    public static final int DEFAULT_NIGHT_START = 22;
    public static final int DEFAULT_NIGHT_END = 7;
    public static final int DEFAULT_NIGHT_PERCENT = 30;

    public final boolean master;
    /** True: light also while the screen is on. False: only while it is off. */
    public final boolean showWhileScreenOn;
    /** True: keep lighting notifications in Do Not Disturb. */
    public final boolean ignoreDnd;
    public final boolean charging;
    public final boolean full;
    public final boolean low;
    public final LedEffect chargingEffect;
    public final LedEffect fullEffect;
    public final LedEffect lowEffect;
    public final int lowLevel;
    public final LightRules rules;
    /** The overall brightness slider, 5..100. */
    public final int brightnessPercent;
    public final boolean nightDim;
    public final int nightStartHour;
    public final int nightEndHour;
    public final int nightPercent;
    public final boolean ambient;

    public LightSettings(boolean master, boolean showWhileScreenOn, boolean ignoreDnd,
                         boolean charging, boolean full, boolean low,
                         LedEffect chargingEffect, LedEffect fullEffect, LedEffect lowEffect, int lowLevel,
                         LightRules rules, int brightnessPercent,
                         boolean nightDim, int nightStartHour, int nightEndHour, int nightPercent, boolean ambient) {
        this.master = master;
        this.showWhileScreenOn = showWhileScreenOn;
        this.ignoreDnd = ignoreDnd;
        this.charging = charging;
        this.full = full;
        this.low = low;
        this.chargingEffect = chargingEffect;
        this.fullEffect = fullEffect;
        this.lowEffect = lowEffect;
        this.lowLevel = lowLevel;
        this.rules = rules;
        this.brightnessPercent = brightnessPercent;
        this.nightDim = nightDim;
        this.nightStartHour = nightStartHour;
        this.nightEndHour = nightEndHour;
        this.nightPercent = nightPercent;
        this.ambient = ambient;
    }

    /** Amber, breathing slowly. */
    public static LedEffect defaultCharging() {
        return LedEffect.breathe(0xFFA000, 4000);
    }

    /** Steady green. */
    public static LedEffect defaultFull() {
        return LedEffect.solid(0x00FF00);
    }

    /** Red, a short blink every three seconds. */
    public static LedEffect defaultLow() {
        return LedEffect.blink(0xFF0000, 500, 2500);
    }
}
