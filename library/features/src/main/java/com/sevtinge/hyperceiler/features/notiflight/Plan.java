package com.sevtinge.hyperceiler.features.notiflight;

/** What the LED should do right now: dark, or one concrete effect (colours already filled in). */
public final class Plan {
    public static final Plan OFF = new Plan(null);
    /** Moving effects stop after this long and the light stays on steadily, so the tablet can sleep. */
    public static final long ANIMATION_BUDGET_MS = 10L * 60 * 1000;

    /** Null for OFF. Always a steady or animated effect with FIXED colours. */
    public final LedEffect effect;

    private Plan(LedEffect effect) {
        this.effect = effect;
    }

    /** A plan for a resolved effect; effects that never light give {@link #OFF}. */
    public static Plan of(LedEffect effect) {
        if (effect == null || !effect.lights() || effect.type == LedEffect.Type.APP) {
            return OFF;
        }
        return new Plan(effect);
    }

    public static Plan solid(int rgb) {
        return (rgb & 0xFFFFFF) == 0 ? OFF : of(LedEffect.solid(rgb));
    }

    public static Plan blink(int rgb, int onMs, int offMs) {
        return (rgb & 0xFFFFFF) == 0 ? OFF : of(LedEffect.blink(rgb, onMs, offMs));
    }

    public static Plan breathe(int rgb, int periodMs) {
        return (rgb & 0xFFFFFF) == 0 ? OFF : of(LedEffect.breathe(rgb, periodMs));
    }

    public boolean lit() {
        return effect != null;
    }

    public boolean animated() {
        return effect != null && effect.animated();
    }

    /** The same light without movement. */
    public Plan settled() {
        return effect == null || !effect.animated() ? this : of(effect.settled());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Plan p && java.util.Objects.equals(p.effect, effect);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hashCode(effect);
    }

    @Override
    public String toString() {
        return effect == null ? "OFF" : effect.toString();
    }
}
