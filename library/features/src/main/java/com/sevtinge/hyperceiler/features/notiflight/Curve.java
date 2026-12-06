package com.sevtinge.hyperceiler.features.notiflight;

/** The shape of a fade: how quickly the light moves at the start and at the end of a change. */
public enum Curve {
    /** Even speed. */
    LINEAR,
    /** Slow start and end (smoothstep). */
    SMOOTH,
    /** Material "standard": gentle start, long soft landing. */
    STANDARD,
    /** Material "emphasized decelerate": quick start, very long soft landing. */
    EMPHASIZED,
    /** Critically damped spring: fast, then settles without overshoot. */
    SPRING;

    private static final float SPRING_W = 9f;
    private static final float SPRING_NORM = 1f - (1f + SPRING_W) * (float) Math.exp(-SPRING_W);

    /** Input and output are 0..1. */
    public float apply(float x) {
        x = Easing.clamp01(x);
        switch (this) {
            case LINEAR:
                return x;
            case SMOOTH:
                return Easing.smoothstep(x);
            case STANDARD:
                return Easing.bezier(0.2f, 0f, 0f, 1f, x);
            case EMPHASIZED:
                return Easing.emphasizedDecelerate(x);
            default:
                float wx = SPRING_W * x;
                return (1f - (1f + wx) * (float) Math.exp(-wx)) / SPRING_NORM;
        }
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Curve parse(String value, Curve fallback) {
        if (value != null) {
            for (Curve c : values()) {
                if (c.name().equalsIgnoreCase(value)) {
                    return c;
                }
            }
        }
        return fallback;
    }
}
