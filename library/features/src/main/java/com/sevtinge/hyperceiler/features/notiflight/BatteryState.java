package com.sevtinge.hyperceiler.features.notiflight;

/** The battery as the LED cares about it. */
public final class BatteryState {
    public static final int LOW_LEVEL = 15;

    public final int level;
    public final boolean plugged;
    public final boolean full;

    public BatteryState(int level, boolean plugged, boolean full) {
        this.level = level;
        this.plugged = plugged;
        this.full = full || (plugged && level >= 100);
    }
}
