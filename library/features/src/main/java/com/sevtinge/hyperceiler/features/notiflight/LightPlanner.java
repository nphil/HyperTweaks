package com.sevtinge.hyperceiler.features.notiflight;

/** Decides what the LED does from the notification, the battery, the screen and Do Not Disturb. */
public final class LightPlanner {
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
     * @param palette      the live system palette colours (for effects that follow it)
     */
    public static Plan plan(LightSettings s, LightRequest notification, BatteryState battery,
                            boolean screenOn, boolean dndOn, int[] palette) {
        if (!s.master || (screenOn && !s.showWhileScreenOn)) {
            return Plan.OFF;
        }
        if (notification != null && notification.rgb != 0 && !(dndOn && !s.ignoreDnd)) {
            Plan p = forNotification(s, notification, palette);
            if (p.lit()) {
                return p;
            }
        }
        return forBattery(s, battery, palette);
    }

    /** An effect shown on request (the editor's preview): the notification colour is {@code ownRgb}. */
    public static Plan preview(LedEffect effect, int ownRgb, int[] palette) {
        return effect.type == LedEffect.Type.APP ? Plan.solid(ownRgb) : Plan.of(effect.resolved(ownRgb, palette));
    }

    private static Plan forNotification(LightSettings s, LightRequest n, int[] palette) {
        LedEffect fx = n.effect != null ? n.effect : s.rules.get(LightRules.DEFAULT);
        if (fx == null || fx.type == LedEffect.Type.APP) {
            boolean asked = n.timed && n.onMs > 0 && n.offMs > 0;
            return asked ? Plan.blink(n.rgb, clamp(n.onMs), clamp(n.offMs)) : Plan.solid(n.rgb);
        }
        return Plan.of(fx.resolved(n.rgb, palette));
    }

    private static int clamp(int ms) {
        return Math.max(MIN_BLINK_MS, Math.min(MAX_BLINK_MS, ms));
    }

    private static Plan forBattery(LightSettings s, BatteryState b, int[] palette) {
        if (b == null) {
            return Plan.OFF;
        }
        if (b.plugged) {
            if (b.full) {
                return s.full ? Plan.of(s.fullEffect.resolved(0x00FF00, palette)) : Plan.OFF;
            }
            return s.charging ? Plan.of(s.chargingEffect.resolved(0xFFA000, palette)) : Plan.OFF;
        }
        if (s.low && b.level >= 0 && b.level <= s.lowLevel) {
            return Plan.of(s.lowEffect.resolved(0xFF0000, palette));
        }
        return Plan.OFF;
    }
}
