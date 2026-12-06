package com.sevtinge.hyperceiler.features.notiflight;

/** Motion curves: input and output are 0..1. */
public final class Easing {
    private Easing() {
    }

    public static float clamp01(float x) {
        return x < 0f ? 0f : Math.min(x, 1f);
    }

    /** 3x^2 - 2x^3: slow start and end. */
    public static float smoothstep(float x) {
        x = clamp01(x);
        return x * x * (3f - 2f * x);
    }

    /** Material "emphasized decelerate": quick start, long soft landing. */
    public static float emphasizedDecelerate(float x) {
        return bezier(0.05f, 0.7f, 0.1f, 1f, x);
    }

    /** A CSS-style cubic bezier from (0,0) to (1,1) through two control points. */
    public static float bezier(float x1, float y1, float x2, float y2, float x) {
        x = clamp01(x);
        float lo = 0f;
        float hi = 1f;
        float s = x;
        for (int i = 0; i < 24; i++) {
            float bx = cubic(x1, x2, s);
            if (Math.abs(bx - x) < 1e-5f) {
                break;
            }
            if (bx < x) {
                lo = s;
            } else {
                hi = s;
            }
            s = (lo + hi) / 2f;
        }
        return cubic(y1, y2, s);
    }

    private static float cubic(float p1, float p2, float s) {
        float u = 1f - s;
        return 3f * u * u * s * p1 + 3f * u * s * s * p2 + s * s * s;
    }
}
