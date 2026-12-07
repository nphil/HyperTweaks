/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.luxramp;

/**
 * Brightness the system hands to the display (float 0..1) versus the light the user gets, with a super-dim zone.
 * Stock: 0.0017098 (2 nits, raw 7) .. 0.49975574 (600 nits) .. 1.0 (800 nits, sunlight), linear in nits. With a floor below 2 nits
 * the part of the range under {@link #KNEE} becomes logarithmic in nits from the floor up, so the bottom of the slider and of the
 * automatic curve gets fine, very dim steps. The backlight (raw 4 at its lowest, the panel driver's minimum) carries what it can;
 * the rest is a plain darkening of the picture ({@link #scale}). Above the knee nothing changes. Pure Java, no Android.
 */
public final class DimMap {
    public static final float B_MIN = 0.001709819f;
    public static final float B_NORMAL_MAX = 0.49975574f;
    public static final float KNEE = 0.05f;
    public static final float STOCK_FLOOR_NITS = 2f;
    public static final int RAW_MAX = 4095;
    /** The panel driver's lowest non-zero backlight level (devicetree bl-min-level). */
    public static final int RAW_MIN = 4;
    /** Where relative to a raw step the value sent to the display sits. Measured on the tablet, the composer lands about 1.25 steps above the value (3.75 and 4.25 both give 5, 10.75 gives 12, 313.75 gives 315, 2045.75 gives 2047): about floor(x + 1.25). A step of 0.75 below gives the wanted level. */
    public static final float RAW_BIAS = -0.75f;
    /** The dimmest floor the user may pick, in nits. */
    public static final float FLOOR_MIN_NITS = 0.05f;

    private static final float SLOPE_LOW = (LuxCurve.NITS_NORMAL_MAX - STOCK_FLOOR_NITS) / (B_NORMAL_MAX - B_MIN);
    private static final float SLOPE_HIGH = (LuxCurve.NITS_MAX - LuxCurve.NITS_NORMAL_MAX) / (1f - B_NORMAL_MAX);

    private DimMap() {
    }

    public static float clampFloor(float floorNits) {
        return Float.isNaN(floorNits) ? STOCK_FLOOR_NITS : Math.max(FLOOR_MIN_NITS, Math.min(STOCK_FLOOR_NITS, floorNits));
    }

    /** Stock nits of a system brightness value (linear pieces, extended linearly below the stock minimum). */
    public static float stockNits(float b) {
        return b <= B_NORMAL_MAX ? STOCK_FLOOR_NITS + (b - B_MIN) * SLOPE_LOW
            : LuxCurve.NITS_NORMAL_MAX + (b - B_NORMAL_MAX) * SLOPE_HIGH;
    }

    /** Inverse of {@link #stockNits}. */
    public static float stockBrightness(float nits) {
        return nits <= LuxCurve.NITS_NORMAL_MAX ? B_MIN + (nits - STOCK_FLOOR_NITS) / SLOPE_LOW
            : B_NORMAL_MAX + (nits - LuxCurve.NITS_NORMAL_MAX) / SLOPE_HIGH;
    }

    /** Whether the super-dim zone is active for this floor. */
    public static boolean zoneActive(float floorNits) {
        return floorNits < STOCK_FLOOR_NITS;
    }

    /** The light of a system brightness value for this floor. */
    public static float nits(float b, float floorNits) {
        if (!zoneActive(floorNits) || b >= KNEE) {
            return stockNits(b);
        }
        if (b <= B_MIN) {
            return floorNits;
        }
        float top = stockNits(KNEE);
        float t = (b - B_MIN) / (KNEE - B_MIN);
        return floorNits * (float) Math.pow(top / floorNits, t);
    }

    /** The system brightness value that gives this light for this floor, within [B_MIN, 1]. */
    public static float brightness(float nits, float floorNits) {
        float b;
        if (!zoneActive(floorNits) || nits >= stockNits(KNEE)) {
            b = stockBrightness(nits);
        } else if (nits <= floorNits) {
            b = B_MIN;
        } else {
            float top = stockNits(KNEE);
            float t = (float) (Math.log(nits / floorNits) / Math.log(top / floorNits));
            b = B_MIN + t * (KNEE - B_MIN);
        }
        return Math.max(B_MIN, Math.min(1f, b));
    }

    /** The backlight level (raw) that carries {@code nits} without being dimmer than it: the next level up, at least {@link #RAW_MIN}. */
    public static int raw(float nits) {
        int raw = (int) Math.ceil(stockBrightness(nits) * RAW_MAX - 1e-4);
        return Math.max(RAW_MIN, Math.min(RAW_MAX, raw));
    }

    /** What to send to the display instead of system brightness {@code b}; equals {@code b} wherever stock behaviour applies. */
    public static float backlight(float b, float floorNits) {
        if (!(b > 0f) || !zoneActive(floorNits) || b >= KNEE) {
            return b;
        }
        return (raw(nits(b, floorNits)) + RAW_BIAS) / RAW_MAX;
    }

    /** Picture darkening (1 = none) that makes up the difference between the light wanted and the light the backlight level gives. */
    public static float scale(float b, float floorNits) {
        if (!(b > 0f) || !zoneActive(floorNits) || b >= KNEE) {
            return 1f;
        }
        float want = nits(b, floorNits);
        float have = stockNits(raw(want) / (float) RAW_MAX);
        return have <= 0f ? 1f : Math.max(0f, Math.min(1f, want / have));
    }
}
