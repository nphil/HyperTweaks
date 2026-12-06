package com.sevtinge.hyperceiler.features.notiflight;

/** What the user chose on the Notification light page. */
public final class LightSettings {
    public enum Effect {
        /** Follow what the app asked for: steady, or blinking with its own timing. */
        APP,
        SOLID,
        BLINK,
        BREATHE;

        public static Effect parse(String value) {
            if (value != null) {
                for (Effect e : values()) {
                    if (e.name().equalsIgnoreCase(value)) {
                        return e;
                    }
                }
            }
            return APP;
        }
    }

    public final boolean master;
    /** True: light also while the screen is on. False: only while it is off. */
    public final boolean showWhileScreenOn;
    /** True: keep lighting notifications in Do Not Disturb. */
    public final boolean ignoreDnd;
    public final Effect effect;
    public final boolean charging;
    public final boolean full;
    public final boolean low;
    public final AppColors apps;

    public LightSettings(boolean master, boolean showWhileScreenOn, boolean ignoreDnd, Effect effect,
                         boolean charging, boolean full, boolean low, AppColors apps) {
        this.master = master;
        this.showWhileScreenOn = showWhileScreenOn;
        this.ignoreDnd = ignoreDnd;
        this.effect = effect;
        this.charging = charging;
        this.full = full;
        this.low = low;
        this.apps = apps;
    }
}
