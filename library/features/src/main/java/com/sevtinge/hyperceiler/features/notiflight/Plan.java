package com.sevtinge.hyperceiler.features.notiflight;

import java.util.Objects;

/** What the LED should do right now. */
public final class Plan {
    public enum Kind {OFF, SOLID, BLINK, BREATHE}

    public static final Plan OFF = new Plan(Kind.OFF, 0, 0, 0);
    /** Blinking and breathing stop after this long and the colour stays on, so the tablet can sleep. */
    public static final long ANIMATION_BUDGET_MS = 10L * 60 * 1000;

    public final Kind kind;
    /** 0xRRGGBB */
    public final int rgb;
    /** Blink timing (BLINK) or the length of one breath in onMs (BREATHE). */
    public final int onMs;
    public final int offMs;

    private Plan(Kind kind, int rgb, int onMs, int offMs) {
        this.kind = kind;
        this.rgb = rgb & 0xFFFFFF;
        this.onMs = onMs;
        this.offMs = offMs;
    }

    public static Plan solid(int rgb) {
        return (rgb & 0xFFFFFF) == 0 ? OFF : new Plan(Kind.SOLID, rgb, 0, 0);
    }

    public static Plan blink(int rgb, int onMs, int offMs) {
        return (rgb & 0xFFFFFF) == 0 ? OFF : new Plan(Kind.BLINK, rgb, onMs, offMs);
    }

    public static Plan breathe(int rgb, int periodMs) {
        return (rgb & 0xFFFFFF) == 0 ? OFF : new Plan(Kind.BREATHE, rgb, periodMs, 0);
    }

    public int periodMs() {
        return onMs;
    }

    public boolean animated() {
        return kind == Kind.BLINK || kind == Kind.BREATHE;
    }

    /** The same colour without movement. */
    public Plan settled() {
        return animated() ? solid(rgb) : this;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Plan p && p.kind == kind && p.rgb == rgb && p.onMs == onMs && p.offMs == offMs;
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, rgb, onMs, offMs);
    }

    @Override
    public String toString() {
        return kind + String.format(" #%06X %d/%d", rgb, onMs, offMs);
    }
}
