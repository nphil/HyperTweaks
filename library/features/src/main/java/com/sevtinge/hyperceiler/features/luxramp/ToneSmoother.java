/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.luxramp;

/**
 * Makes the ambient colour move like a slow tide: the sensor's reading is smoothed in mired (time constant {@link #TAU_S}), small
 * differences are ignored (hysteresis), and the applied value never moves faster than {@link #MAX_MIRED_PER_S}, so no step is
 * visible. Without a valid reading it returns to neutral (D65) at the same slow speed. Pure Java, no Android.
 */
public final class ToneSmoother {
    public static final float TAU_S = 8f;
    public static final float HYSTERESIS_MIRED = 6f;
    public static final float MAX_MIRED_PER_S = 3f;

    private float smoothed = ToneMath.D65_MIRED;
    private float applied = ToneMath.D65_MIRED;
    private boolean moving;

    /** Advances by {@code dtSeconds}; {@code readingMired} is NaN when the sensor has nothing usable. Returns the mired to apply. */
    public float step(float readingMired, float dtSeconds) {
        float target = Float.isNaN(readingMired) ? ToneMath.D65_MIRED : ToneMath.clampMired(readingMired);
        float a = 1f - (float) Math.exp(-dtSeconds / TAU_S);
        smoothed += (target - smoothed) * a;
        float diff = smoothed - applied;
        if (!moving && (Math.abs(diff) > HYSTERESIS_MIRED || (Float.isNaN(readingMired) && Math.abs(diff) > 0.01f))) {
            moving = true;
        }
        if (moving) {
            float max = MAX_MIRED_PER_S * dtSeconds;
            applied += Math.max(-max, Math.min(max, diff));
            if (Math.abs(smoothed - applied) < 0.5f) {
                moving = false;
            }
        }
        return applied;
    }

    /** Back to neutral at once (the feature was switched off). */
    public void reset() {
        smoothed = ToneMath.D65_MIRED;
        applied = ToneMath.D65_MIRED;
        moving = false;
    }

    public float applied() {
        return applied;
    }
}
