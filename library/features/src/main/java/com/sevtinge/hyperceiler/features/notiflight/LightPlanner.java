package com.sevtinge.hyperceiler.features.notiflight;

/** Decides what the LED does from the notification, the battery, the screen and Do Not Disturb. */
public final class LightPlanner {
    public static final int CHARGING_RGB = 0xFFA000;
    public static final int FULL_RGB = 0x00FF00;
    public static final int LOW_RGB = 0xFF0000;
    public static final int LOW_ON_MS = 500;
    public static final int LOW_OFF_MS = 2500;
    public static final int DEFAULT_ON_MS = 500;
    public static final int DEFAULT_OFF_MS = 2000;
    private static final int MIN_BLINK_MS = 50;
    private static final int MAX_BLINK_MS = 10000;

    private LightPlanner() {
    }

    /**
     * A notification beats the battery. Do Not Disturb silences notifications only; the battery
     * lights have their own switches.
     *
     * @param notification the newest notification light request, or null
     * @param battery      the battery, or null when not known yet
     */
    public static Plan plan(LightSettings s, LightRequest notification, BatteryState battery,
                            boolean screenOn, boolean dndOn) {
        if (!s.master || (screenOn && !s.showWhileScreenOn)) {
            return Plan.OFF;
        }
        if (notification != null && notification.rgb != 0 && !(dndOn && !s.ignoreDnd)) {
            return forNotification(s.effect, notification);
        }
        return forBattery(s, battery);
    }

    private static Plan forNotification(LightSettings.Effect effect, LightRequest n) {
        boolean asked = n.timed && n.onMs > 0 && n.offMs > 0;
        switch (effect) {
            case SOLID:
                return Plan.solid(n.rgb);
            case BLINK:
                return blink(n.rgb, asked ? n.onMs : DEFAULT_ON_MS, asked ? n.offMs : DEFAULT_OFF_MS);
            case BREATHE:
                return Plan.breathe(n.rgb, asked ? Breath.periodFor(n.onMs, n.offMs) : Breath.DEFAULT_PERIOD_MS);
            default:
                return asked ? blink(n.rgb, n.onMs, n.offMs) : Plan.solid(n.rgb);
        }
    }

    private static Plan blink(int rgb, int onMs, int offMs) {
        return Plan.blink(rgb, clamp(onMs), clamp(offMs));
    }

    private static int clamp(int ms) {
        return Math.max(MIN_BLINK_MS, Math.min(MAX_BLINK_MS, ms));
    }

    private static Plan forBattery(LightSettings s, BatteryState b) {
        if (b == null) {
            return Plan.OFF;
        }
        if (b.plugged) {
            if (b.full) {
                return s.full ? Plan.solid(FULL_RGB) : Plan.OFF;
            }
            return s.charging ? Plan.breathe(CHARGING_RGB, Breath.DEFAULT_PERIOD_MS) : Plan.OFF;
        }
        if (s.low && b.level >= 0 && b.level <= BatteryState.LOW_LEVEL) {
            return Plan.blink(LOW_RGB, LOW_ON_MS, LOW_OFF_MS);
        }
        return Plan.OFF;
    }
}
